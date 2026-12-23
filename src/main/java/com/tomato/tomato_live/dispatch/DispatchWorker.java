package com.tomato.tomato_live.dispatch;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import com.tomato.tomato_live.rider.RiderLocations;

/** Takes due jobs from the queue and offers each order to the nearest free rider. */
@Component
public class DispatchWorker {

    static final int ACCEPT_WINDOW_SECONDS = 30;
    private static final Logger log = LoggerFactory.getLogger(DispatchWorker.class);

    private record Target(String status, UUID riderId, Double lat, Double lng) {
    }

    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;
    private final RiderLocations locations;
    private final double radiusKm;

    DispatchWorker(JdbcTemplate jdbc, TransactionTemplate tx, RiderLocations locations,
            @Value("${app.dispatch-radius-km:5}") double radiusKm) {
        this.jdbc = jdbc;
        this.tx = tx;
        this.locations = locations;
        this.radiusKm = radiusKm;
    }

    @Scheduled(fixedDelay = 500)
    void run() {
        for (int i = 0; i < 100; i++) {
            UUID[] current = new UUID[1];
            try {
                if (!Boolean.TRUE.equals(tx.execute(s -> processNext(current)))) {
                    return;
                }
            } catch (RuntimeException e) {
                log.warn("Dispatch failed for order {}", current[0], e);
                if (current[0] != null) {
                    later(current[0], 5);
                }
                return;
            }
        }
    }

    /** One job per transaction. SKIP LOCKED lets several workers share the queue safely. */
    private boolean processNext(UUID[] current) {
        var due = jdbc.queryForList("SELECT order_id FROM dispatch_jobs WHERE next_attempt_at <= clock_timestamp() "
                + "ORDER BY next_attempt_at LIMIT 1 FOR UPDATE SKIP LOCKED", UUID.class);
        if (due.isEmpty()) {
            return false;
        }
        UUID orderId = due.get(0);
        current[0] = orderId;

        jdbc.update("UPDATE offers SET status = 'EXPIRED' WHERE order_id = ? AND status = 'PENDING' "
                + "AND expires_at <= clock_timestamp()", orderId);

        Target order = jdbc.queryForObject(
                "SELECT o.status, o.rider_id, coalesce(u.lat, o.delivery_lat) AS lat, "
                        + "coalesce(u.lng, o.delivery_lng) AS lng "
                        + "FROM orders o JOIN users u ON u.id = o.restaurant_id WHERE o.id = ?",
                (rs, n) -> new Target(rs.getString("status"), rs.getObject("rider_id", UUID.class),
                        rs.getObject("lat", Double.class), rs.getObject("lng", Double.class)),
                orderId);

        if (!"READY".equals(order.status()) || order.riderId() != null) {
            jdbc.update("UPDATE offers SET status = 'EXPIRED' WHERE order_id = ? AND status = 'PENDING'", orderId);
            jdbc.update("DELETE FROM dispatch_jobs WHERE order_id = ?", orderId);
            return true;
        }
        long live = jdbc.queryForObject("SELECT count(*) FROM offers WHERE order_id = ? "
                + "AND status IN ('PENDING', 'ACCEPTED')", Long.class, orderId);
        if (live > 0) {
            later(orderId, 1); // still waiting for the rider to answer
            return true;
        }
        if (order.lat() == null || order.lng() == null || !offer(orderId, order)) {
            later(orderId, 2); // nobody free nearby yet
            return true;
        }
        later(orderId, 1);
        return true;
    }

    private boolean offer(UUID orderId, Target order) {
        Map<UUID, Long> asked = new HashMap<>();
        jdbc.query("SELECT rider_id, count(*) AS times FROM offers WHERE order_id = ? GROUP BY rider_id",
                rs -> {
                    asked.put(rs.getObject("rider_id", UUID.class), rs.getLong("times"));
                }, orderId);

        var candidates = new ArrayList<>(locations.nearby(order.lat(), order.lng(), radiusKm, 200));
        // Riders not yet asked come first; the sort keeps nearest-first order within each group.
        candidates.sort(Comparator.comparingLong(c -> asked.getOrDefault(c.riderId(), 0L)));

        for (var candidate : candidates) {
            UUID riderId = candidate.riderId();
            var capacity = jdbc.queryForList("SELECT coalesce(capacity, 1) FROM users WHERE id = ? "
                    + "AND role = 'RIDER' FOR NO KEY UPDATE SKIP LOCKED", Integer.class, riderId);
            if (capacity.isEmpty()) {
                continue;
            }
            // Offers still waiting for an answer reserve a place too.
            long load = jdbc.queryForObject("SELECT "
                    + "(SELECT count(*) FROM orders WHERE rider_id = ? AND status IN ('READY', 'PICKED_UP')) + "
                    + "(SELECT count(*) FROM offers WHERE rider_id = ? AND status = 'PENDING' "
                    + "AND expires_at > clock_timestamp())", Long.class, riderId, riderId);
            if (load < capacity.get(0)) {
                jdbc.update("INSERT INTO offers (id, order_id, rider_id, status, expires_at) VALUES (?, ?, ?, "
                        + "'PENDING', clock_timestamp() + interval '" + ACCEPT_WINDOW_SECONDS + " seconds')",
                        UUID.randomUUID(), orderId, riderId);
                return true;
            }
        }
        return false;
    }

    private void later(UUID orderId, int seconds) {
        jdbc.update("UPDATE dispatch_jobs SET next_attempt_at = clock_timestamp() + ? * interval '1 second' "
                + "WHERE order_id = ?", seconds, orderId);
    }
}
