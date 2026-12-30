package com.example.tokenvault;

import java.security.SecureRandom;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class TokenService {
    public record TokenView(UUID id, String token, String last4, String status) {}

    private final JdbcTemplate db;
    private final KeyRing keys;
    private final SecureRandom random = new SecureRandom();

    public TokenService(JdbcTemplate db, KeyRing keys) {
        this.db = db;
        this.keys = keys;
    }

    @Transactional
    public TokenView create(String requestorId, String idemKey, String pan) {
        UUID id = UUID.randomUUID();
        int claimed = db.update(
            "insert into idempotency values (?, ?, ?, ?) on conflict do nothing",
            requestorId, idemKey, keys.sign("request|" + pan), id);

        if (claimed == 0) {
            var earlier = db.queryForMap(
                "select request_hash, token_id from idempotency where requestor_id = ? and idem_key = ?",
                requestorId, idemKey);
            if (!keys.matches("request|" + pan, (String) earlier.get("request_hash"))) {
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
            id, token, keys.sign("pan|" + pan), pan.substring(pan.length() - 4), requestorId);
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
}