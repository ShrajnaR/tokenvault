package com.example.tokenvault;

import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class LifecycleService {
    public enum Status { ACTIVE, SUSPENDED, DELETED }

    private final JdbcTemplate db;

    public LifecycleService(JdbcTemplate db) { this.db = db; }

    @Transactional
    public Status change(String requestorId, UUID id, Status target) {
        // Lock the row so two changes cannot run at the same time
        List<String> rows = db.queryForList(
            "select status from token where id = ? and requestor_id = ? for update",
            String.class, id, requestorId);
        if (rows.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND);

        Status current = Status.valueOf(rows.get(0));
        if (current == target) return current; // a repeat changes nothing
        if (current == Status.DELETED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Token is deleted");
        }

        db.update("update token set status = ? where id = ?", target.name(), id);
        db.update("""
            insert into token_audit (token_id, actor, from_status, to_status)
            values (?, ?, ?, ?)
            """, id, requestorId, current.name(), target.name());
        return target;
    }
}