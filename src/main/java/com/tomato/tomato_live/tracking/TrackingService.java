package com.tomato.tomato_live.tracking;

import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import com.tomato.tomato_live.rider.RiderLocations;

/** Keeps the open streams and pushes each one the latest state every second. */
@Service
public class TrackingService {

    record Location(double lat, double lng) {
    }

    record Update(UUID orderId, String status, UUID riderId, Location riderLocation, Long etaSeconds) {
    }

    private record Subscriber(UUID orderId, SseEmitter emitter) {
    }

    private static final Logger log = LoggerFactory.getLogger(TrackingService.class);

    private final List<Subscriber> subscribers = new CopyOnWriteArrayList<>();
    private final JdbcTemplate jdbc;
    private final RiderLocations locations;

    TrackingService(JdbcTemplate jdbc, RiderLocations locations) {
        this.jdbc = jdbc;
        this.locations = locations;
    }

    public record Live(Long etaSeconds, boolean riderOnline) {
    }

    /** The same ETA that tracking shows, for the support assistant. */
    public Live live(UUID orderId) {
        Update update = read(orderId);
        return new Live(update.etaSeconds(), update.riderLocation() != null);
    }

    /** The caller must already have checked that this user may see the order. */
    SseEmitter subscribe(UUID orderId) {
        var subscriber = new Subscriber(orderId, new SseEmitter(30 * 60 * 1000L));
        Runnable remove = () -> subscribers.remove(subscriber);
        subscriber.emitter().onCompletion(remove);
        subscriber.emitter().onTimeout(remove);
        subscriber.emitter().onError(e -> remove.run());
        if (send(subscriber)) {
            subscribers.add(subscriber);
        }
        return subscriber.emitter();
    }

    @Scheduled(fixedDelay = 1000)
    void push() {
        for (Subscriber subscriber : subscribers) {
            if (!send(subscriber)) {
                subscribers.remove(subscriber);
            }
        }
    }

    /** Returns false when the stream is finished or broken. */
    private boolean send(Subscriber subscriber) {
        try {
            Update update = read(subscriber.orderId());
            subscriber.emitter().send(SseEmitter.event().name("update").data(update, MediaType.APPLICATION_JSON));
            if ("DELIVERED".equals(update.status()) || "CANCELLED".equals(update.status())) {
                subscriber.emitter().complete();
                return false;
            }
            return true;
        } catch (IOException | IllegalStateException e) {
            return false; // the customer closed the connection
        } catch (RuntimeException e) {
            log.warn("Tracking failed for order {}", subscriber.orderId(), e);
            return true;
        }
    }

    private Update read(UUID orderId) {
        return jdbc.queryForObject(
                "SELECT o.status, o.rider_id, o.created_at, coalesce(o.delivery_lat, c.lat) AS delivery_lat, "
        + "coalesce(o.delivery_lng, c.lng) AS delivery_lng, u.lat, u.lng "
        + "FROM orders o JOIN users u ON u.id = o.restaurant_id "
        + "JOIN users c ON c.id = o.customer_id WHERE o.id = ?",
                (rs, n) -> {
                    String status = rs.getString("status");
                    UUID riderId = rs.getObject("rider_id", UUID.class);
                    Eta.Point rider = riderId == null ? null : locations.position(riderId)
                            .map(p -> new Eta.Point(p.lat(), p.lng())).orElse(null);
                    long age = Instant.now().getEpochSecond()
                            - rs.getTimestamp("created_at").toInstant().getEpochSecond();
                    Long eta = Eta.seconds(status, rider,
                            point(rs.getObject("lat", Double.class), rs.getObject("lng", Double.class)),
                            point(rs.getObject("delivery_lat", Double.class),
                                    rs.getObject("delivery_lng", Double.class)),
                            age);
                    return new Update(orderId, status, riderId,
                            rider == null ? null : new Location(rider.lat(), rider.lng()), eta);
                }, orderId);
    }

    private static Eta.Point point(Double lat, Double lng) {
        return lat == null || lng == null ? null : new Eta.Point(lat, lng);
    }
}
