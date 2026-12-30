package com.example.tokenvault;

import java.nio.charset.StandardCharsets;
import java.security.*;
import java.security.spec.X509EncodedKeySpec;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class MandateService {
    private final JdbcTemplate db;

    public MandateService(JdbcTemplate db) { this.db = db; }

    @Transactional
    public UUID create(String owner, UUID tokenId, String merchantId,
                       long budget, Instant expiresAt, String publicKey) {
        List<String> status = db.queryForList(
            "select status from token where id = ? and requestor_id = ? for update",
            String.class, tokenId, owner);
        if (status.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        if (!status.get(0).equals("ACTIVE"))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Token is not active");
        try {
            parseKey(publicKey);
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid public key");
        }
        UUID id = UUID.randomUUID();
        db.update("""
            insert into mandate (id, token_id, merchant_id, total_budget, expires_at, public_key)
            values (?, ?, ?, ?, ?, ?)
            """, id, tokenId, merchantId, budget, Timestamp.from(expiresAt), publicKey);
        return id;
    }

    public void revoke(String owner, UUID mandateId) {
        int rows = db.update("""
            update mandate m set revoked_at = coalesce(m.revoked_at, now())
            from token t
            where m.token_id = t.id and m.id = ? and t.requestor_id = ?
            """, mandateId, owner);
        if (rows == 0) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    }

    public String verify(String owner, UUID mandateId, String merchantId,
                         long amount, String requestId, String signature) {
        var rows = db.queryForList("""
            select m.merchant_id, m.expires_at, m.public_key, m.revoked_at, t.status
            from mandate m join token t on t.id = m.token_id
            where m.id = ? and t.requestor_id = ?
            """, mandateId, owner);
        if (rows.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        var m = rows.get(0);

        if (m.get("revoked_at") != null) return "REVOKED";
        if (!"ACTIVE".equals(m.get("status"))) return "TOKEN_NOT_ACTIVE";
        if (!((Timestamp) m.get("expires_at")).toInstant().isAfter(Instant.now())) return "EXPIRED";
        if (!m.get("merchant_id").equals(merchantId)) return "WRONG_MERCHANT";

        String message = mandateId + "|" + merchantId + "|" + amount + "|" + requestId;
        try {
            Signature verifier = Signature.getInstance("Ed25519");
            verifier.initVerify(parseKey((String) m.get("public_key")));
            verifier.update(message.getBytes(StandardCharsets.UTF_8));
            return verifier.verify(Base64.getDecoder().decode(signature)) ? "VALID" : "BAD_SIGNATURE";
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            return "BAD_SIGNATURE";
        }
    }

    private PublicKey parseKey(String base64) throws GeneralSecurityException {
        return KeyFactory.getInstance("Ed25519")
            .generatePublic(new X509EncodedKeySpec(Base64.getDecoder().decode(base64)));
    }
}