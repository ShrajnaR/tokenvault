package com.example.tokenvault;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.security.*;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.IntFunction;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest
class MoneyRulesTest {
    @Autowired TokenService tokens;
    @Autowired MandateService mandates;
    @Autowired PaymentService payments;
    @Autowired JdbcTemplate db;

    record Agent(UUID mandateId, PrivateKey key) {}

    @Test
    void concurrentPaymentsNeverExceedTheLimit() throws Exception {
        Agent agent = newAgent(50_000);
        List<String> results = atOnce(100, i -> pay(agent, "req-" + i, 1_000));

        assertEquals(50, Collections.frequency(results, "APPROVED"));
        assertEquals(50, Collections.frequency(results, "INSUFFICIENT_BUDGET"));
        assertEquals(50_000L, spent(agent));
    }

    @Test
    void concurrentRetriesChargeOnce() throws Exception {
        Agent agent = newAgent(50_000);
        List<String> results = atOnce(20, i -> pay(agent, "same-request", 1_000));

        assertEquals(20, Collections.frequency(results, "APPROVED"));
        assertEquals(1_000L, spent(agent));
    }

    @Test
    void concurrentCreatesMakeOneToken() throws Exception {
        String key = UUID.randomUUID().toString();
        List<UUID> ids = atOnce(20, i -> tokens.create("shop-1", key, "4111111111111111").id());

        assertEquals(1, new HashSet<>(ids).size());
    }

    @Test
    void revokedMandateCannotPay() throws Exception {
        Agent agent = newAgent(50_000);
        mandates.revoke("shop-1", agent.mandateId());

        assertEquals("REVOKED", pay(agent, "req-1", 1_000));
        assertEquals(0L, spent(agent));
    }

    private Agent newAgent(long budget) throws GeneralSecurityException {
        KeyPair pair = KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
        UUID token = tokens.create("shop-1", UUID.randomUUID().toString(), "4111111111111111").id();
        UUID mandate = mandates.create("shop-1", token, "bookstore", budget,
            Instant.now().plusSeconds(3600),
            Base64.getEncoder().encodeToString(pair.getPublic().getEncoded()));
        return new Agent(mandate, pair.getPrivate());
    }

    private String pay(Agent agent, String requestId, long amount) {
        try {
            Signature signer = Signature.getInstance("Ed25519");
            signer.initSign(agent.key());
            signer.update((agent.mandateId() + "|bookstore|" + amount + "|" + requestId).getBytes("UTF-8"));
            String signature = Base64.getEncoder().encodeToString(signer.sign());
            return payments.pay("shop-1", agent.mandateId(),
                new MandateController.SignedRequest("bookstore", amount, requestId, signature));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private long spent(Agent agent) {
        return db.queryForObject("select spent from mandate where id = ?", Long.class, agent.mandateId());
    }

    private <T> List<T> atOnce(int count, IntFunction<T> task) throws Exception {
        var start = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(count)) {
            List<Future<T>> futures = new ArrayList<>();
            for (int i = 0; i < count; i++) {
                int n = i;
                futures.add(pool.submit(() -> {
                    start.await();
                    return task.apply(n);
                }));
            }
            start.countDown(); // release all threads together
            List<T> results = new ArrayList<>();
            for (var future : futures) results.add(future.get(60, TimeUnit.SECONDS));
            return results;
        }
    }
}