package com.example.tokenvault;

import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class PaymentService {
    private final JdbcTemplate db;
    private final MandateService mandates;

    public PaymentService(JdbcTemplate db, MandateService mandates) {
        this.db = db;
        this.mandates = mandates;
    }

    @Transactional(noRollbackFor = ResponseStatusException.class)
    public String pay(String owner, UUID mandateId, MandateController.SignedRequest r) {
        var rows = db.queryForList("""
            select m.total_budget, m.spent
            from mandate m join token t on t.id = m.token_id
            where m.id = ? and t.requestor_id = ?
            for update
            """, mandateId, owner);
        if (rows.isEmpty()) {
            record(owner, mandateId, r, "NOT_FOUND");
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }

        var earlier = db.queryForList(
            "select merchant_id, amount, signature, result from payment where mandate_id = ? and request_id = ?",
            mandateId, r.requestId());
        if (!earlier.isEmpty()) {
            var p = earlier.get(0);
            boolean same = p.get("merchant_id").equals(r.merchantId())
                && ((Long) p.get("amount")) == r.amount()
                && p.get("signature").equals(r.signature());
            if (!same) {
                record(owner, mandateId, r, "REQUEST_ID_CONFLICT");
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Request ID was used for a different payment");
            }
            record(owner, mandateId, r, "REPLAY_" + p.get("result"));
            return (String) p.get("result");
        }

        String check = mandates.verify(owner, mandateId, r.merchantId(),
            r.amount(), r.requestId(), r.signature());
        if (!check.equals("VALID")) {
            record(owner, mandateId, r, check);
            return check;
        }

        long left = (Long) rows.get(0).get("total_budget") - (Long) rows.get(0).get("spent");
        String result = r.amount() <= left ? "APPROVED" : "INSUFFICIENT_BUDGET";

        db.update("""
            insert into payment (mandate_id, request_id, merchant_id, amount, signature, result)
            values (?, ?, ?, ?, ?, ?)
            """, mandateId, r.requestId(), r.merchantId(), r.amount(), r.signature(), result);
        if (result.equals("APPROVED")) {
            db.update("update mandate set spent = spent + ? where id = ?", r.amount(), mandateId);
        }
        record(owner, mandateId, r, result);
        return result;
    }

    private void record(String owner, UUID mandateId,
                        MandateController.SignedRequest r, String outcome) {
        db.update("""
            insert into payment_attempt
                (mandate_id, actor, request_id, merchant_id, amount, outcome)
            values (?, ?, ?, ?, ?, ?)
            """, mandateId, owner, r.requestId(), r.merchantId(), r.amount(), outcome);
    }
}