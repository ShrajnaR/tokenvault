import java.net.URI;
import java.net.http.*;
import java.security.*;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;

public class LoadTest {
    static final HttpClient client = HttpClient.newHttpClient();

    public static void main(String[] args) throws Exception {
        KeyPair pair = KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
        String tokenJson = post("/tokens", "{\"pan\":\"4111111111111111\"}");
        String tokenId = tokenJson.replaceAll(".*\"id\":\"([^\"]+)\".*", "$1");
        String mandateId = post("/tokens/" + tokenId + "/mandates", """
            {"merchantId":"bookstore","totalBudget":1000000,"expiresAt":"%s","publicKey":"%s"}
            """.formatted(Instant.now().plusSeconds(3600),
                Base64.getEncoder().encodeToString(pair.getPublic().getEncoded())))
            .replace("\"", "");

        List<Callable<Long>> calls = new ArrayList<>();
        for (int i = 0; i < 500; i++) {
            String requestId = "load-" + i;
            Signature signer = Signature.getInstance("Ed25519");
            signer.initSign(pair.getPrivate());
            signer.update((mandateId + "|bookstore|100|" + requestId).getBytes("UTF-8"));
            String body = """
                {"merchantId":"bookstore","amount":100,"requestId":"%s","signature":"%s"}
                """.formatted(requestId, Base64.getEncoder().encodeToString(signer.sign()));
            calls.add(() -> {
                long start = System.nanoTime();
                String result = post("/mandates/" + mandateId + "/payments", body);
                if (!result.equals("APPROVED")) throw new IllegalStateException(result);
                return (System.nanoTime() - start) / 1_000_000;
            });
        }

        var pool = Executors.newFixedThreadPool(20);
        try {
            long start = System.nanoTime();
            List<Long> times = new ArrayList<>();
            for (var future : pool.invokeAll(calls)) times.add(future.get());
            double seconds = (System.nanoTime() - start) / 1e9;
            Collections.sort(times);
            System.out.printf("requests/sec: %.0f, p50: %d ms, p95: %d ms%n",
                times.size() / seconds, times.get(249), times.get(474));
        } finally {
            pool.shutdown();
        }
    }

    static String post(String path, String body) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:8080" + path))
            .header("Authorization", "Basic " +
                Base64.getEncoder().encodeToString("shop-1:shop1-dev-only".getBytes()))
            .header("Content-Type", "application/json")
            .header("Idempotency-Key", UUID.randomUUID().toString())
            .POST(HttpRequest.BodyPublishers.ofString(body))
            .build();
        var response = client.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() >= 300) throw new IllegalStateException(response.body());
        return response.body();
    }
}