package com.tomato.tomato_live.dispatch;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.tomato.tomato_live.common.ApiException;

@Service
public class OfferService {

    record Offer(UUID offerId, UUID orderId) {
    }

    private final JdbcTemplate jdbc;

    OfferService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    List<Offer> open(UUID riderId) {
        return jdbc.query("SELECT f.id, f.order_id FROM offers f JOIN orders o ON o.id = f.order_id "
                + "WHERE f.rider_id = ? AND f.status = 'PENDING' AND f.expires_at > clock_timestamp() "
                + "AND o.status = 'READY' AND o.rider_id IS NULL ORDER BY f.created_at",
                (rs, n) -> new Offer(rs.getObject("id", UUID.class), rs.getObject("order_id", UUID.class)),
                riderId);
    }

    /** Any failed check throws, which rolls the whole accept back. */
    @Transactional
    Offer accept(UUID riderId, UUID offerId) {
        // Lock the rider first, so two accepts by one rider are counted one after the other.
        var capacity = jdbc.queryForList("SELECT coalesce(capacity, 1) FROM users WHERE id = ? "
                + "FOR NO KEY UPDATE", Integer.class, riderId);
        var found = jdbc.query("SELECT order_id, status FROM offers WHERE id = ? AND rider_id = ?",
                (rs, n) -> new String[] { rs.getString("order_id"), rs.getString("status") }, offerId, riderId);
        if (capacity.isEmpty() || found.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Offer not found");
        }
        UUID orderId = UUID.fromString(found.get(0)[0]);
        if ("ACCEPTED".equals(found.get(0)[1])) {
            return new Offer(offerId, orderId); // the same accept sent twice
        }
        if (jdbc.update("UPDATE offers SET status = 'ACCEPTED' WHERE id = ? AND status = 'PENDING' "
                + "AND expires_at > clock_timestamp()", offerId) == 0) {
            throw new ApiException(HttpStatus.CONFLICT, "OFFER_EXPIRED", "This offer has expired");
        }
        long active = jdbc.queryForObject("SELECT count(*) FROM orders WHERE rider_id = ? "
                + "AND status IN ('READY', 'PICKED_UP')", Long.class, riderId);
        if (active >= capacity.get(0)) {
            throw new ApiException(HttpStatus.CONFLICT, "RIDER_AT_CAPACITY", "You cannot carry more orders");
        }
        // Succeeds for one rider only: the row must still be unassigned.
        if (jdbc.update("UPDATE orders SET rider_id = ? WHERE id = ? AND status = 'READY' AND rider_id IS NULL",
                riderId, orderId) == 0) {
            throw new ApiException(HttpStatus.CONFLICT, "ORDER_UNAVAILABLE", "This order is no longer available");
        }
        return new Offer(offerId, orderId);
    }
}
