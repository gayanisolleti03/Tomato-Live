package com.tomato.tomato_live.payment;

import java.math.BigDecimal;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.tomato.tomato_live.common.ApiException;

@Service
public class PaymentService {

    private final JdbcTemplate jdbc;

    PaymentService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Returns false if this event id was already processed. */
    @Transactional
    boolean paymentSucceeded(String eventId, UUID orderId, BigDecimal amount) {
        var totals = jdbc.queryForList("SELECT total FROM orders WHERE id = ?", BigDecimal.class, orderId);
        if (totals.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Order not found");
        }
        if (totals.get(0).compareTo(amount) != 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "AMOUNT_MISMATCH",
                    "The amount does not match the order total");
        }
        // The primary key decides: of two copies arriving together, only one inserts.
        int inserted = jdbc.update("INSERT INTO payment_events (id, order_id, amount) VALUES (?, ?, ?) "
                + "ON CONFLICT (id) DO NOTHING", eventId, orderId, amount);
        if (inserted == 0) {
            return false;
        }
        jdbc.update("UPDATE orders SET paid = TRUE WHERE id = ?", orderId);
        return true;
    }
}
