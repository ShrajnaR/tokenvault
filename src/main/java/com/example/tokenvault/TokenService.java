package com.example.tokenvault;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class TokenService {
    public record TokenView(UUID id, String token, String last4, String status) {}

    private final JdbcTemplate db;
    private final SecretKeySpec key;
    private final SecureRandom random = new SecureRandom();

    public TokenService(JdbcTemplate db, @Value("${vault.secret}") String secret) {
        this.db = db;
        this.key = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
    }

    @Transactional
    public TokenView create(String requestorId, String idemKey, String pan) {
        UUID id = UUID.randomUUID();
        String hash = hmac("request|" + pan);

        // Claim the key first. A concurrent retry waits here until we commit.
        int claimed = db.update(
            "insert into idempotency values (?, ?, ?, ?) on conflict do nothing",
            requestorId, idemKey, hash, id);

        if (claimed == 0) {
            var earlier = db.queryForMap(
                "select request_hash, token_id from idempotency where requestor_id = ? and idem_key = ?",
                requestorId, idemKey);
            if (!hash.equals(earlier.get("request_hash"))) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Idempotency key was used for a different request");
            }
            return find((UUID) earlier.get("token_id"));
        }

        String token = "99" + String.format("%014d", random.nextLong(100_000_000_000_000L));
        db.update("""
            insert into token (id, token_value, fingerprint, last4, requestor_id, status)
            values (?, ?, ?, ?, ?, 'ACTIVE')
            """,
            id, token, hmac("pan|" + pan), pan.substring(pan.length() - 4), requestorId);
        db.update("insert into token_audit (token_id, actor, to_status) values (?, ?, 'ACTIVE')",
                id, requestorId);
        return find(id);
    }

    private TokenView find(UUID id) {
        return db.queryForObject(
            "select id, token_value, last4, status from token where id = ?",
            (rs, row) -> new TokenView(rs.getObject("id", UUID.class),
                rs.getString("token_value"), rs.getString("last4"), rs.getString("status")),
            id);
    }

    private String hmac(String data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(key);
            return HexFormat.of().formatHex(mac.doFinal(data.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }
}