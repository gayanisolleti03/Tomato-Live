package com.tomato.tomato_live.dispatch;

import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** A durable queue in PostgreSQL, so a restart loses no work. */
@Component
public class DispatchQueue {

    private final JdbcTemplate jdbc;

    DispatchQueue(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Call inside the transaction that marks the order READY, so both happen or neither does. */
    public void enqueue(UUID orderId) {
        jdbc.update("INSERT INTO dispatch_jobs (order_id) VALUES (?) ON CONFLICT DO NOTHING", orderId);
    }
}
