package com.tomato.tomato_live.support;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import com.tomato.tomato_live.tracking.TrackingService;

@Component
class FactsReader {

    private final JdbcTemplate jdbc;
    private final TrackingService tracking;

    FactsReader(JdbcTemplate jdbc, TrackingService tracking) {
        this.jdbc = jdbc;
        this.tracking = tracking;
    }

    OrderFacts read(UUID orderId) {
        var live = tracking.live(orderId);
        return jdbc.queryForObject("SELECT status, total, paid, rider_id, "
                + "floor(extract(epoch FROM now() - created_at) / 60)::bigint AS age, "
                + "floor(extract(epoch FROM now() - status_changed_at) / 60)::bigint AS in_status "
                + "FROM orders WHERE id = ?", (rs, n) -> {
                    String status = rs.getString("status");
                    boolean paid = rs.getBoolean("paid");
                    boolean assigned = rs.getObject("rider_id") != null;
                    long inStatus = rs.getLong("in_status");
                    DelayReason reason = DelayReason.of(status, paid, assigned, live.riderOnline(), inStatus);
                    Long eta = live.etaSeconds() == null ? null : (live.etaSeconds() + 59) / 60;
                    BigDecimal total = rs.getBigDecimal("total");
                    return new OrderFacts(orderId, status, total, paid, rs.getLong("age"), inStatus, assigned,
                            live.riderOnline(), eta, reason, reason.explanation());
                }, orderId);
    }

    /** The customer's newest order, for questions that do not name one. */
    List<UUID> latestOrderOf(UUID customerId) {
        return jdbc.queryForList("SELECT id FROM orders WHERE customer_id = ? ORDER BY created_at DESC LIMIT 1",
                UUID.class, customerId);
    }

    List<UUID> activeOrders() {
        return jdbc.queryForList("SELECT id FROM orders WHERE status NOT IN ('DELIVERED', 'CANCELLED') "
                + "ORDER BY created_at LIMIT 200", UUID.class);
    }
}
