package com.tomato.tomato_live.rider;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

import org.springframework.data.geo.Distance;
import org.springframework.data.geo.Metrics;
import org.springframework.data.geo.Point;
import org.springframework.data.redis.connection.RedisGeoCommands.GeoSearchCommandArgs;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.domain.geo.GeoReference;
import org.springframework.stereotype.Service;

/**
 * Live rider positions, kept only in Redis. A geo set answers "who is nearest";
 * a sorted set of last-ping times decides who is still online.
 */
@Service
public class RiderLocations {

    static final Duration OFFLINE_AFTER = Duration.ofSeconds(60);
    private static final String GEO = "riders:geo";
    private static final String SEEN = "riders:seen";

    /** Both writes happen together, in one round trip. */
    private static final DefaultRedisScript<Long> PING = new DefaultRedisScript<>("""
            redis.call('GEOADD', KEYS[1], ARGV[1], ARGV[2], ARGV[3])
            redis.call('ZADD', KEYS[2], ARGV[4], ARGV[3])
            return 1
            """, Long.class);

    /** Removes silent riders atomically, so a ping cannot slip in halfway. */
    private static final DefaultRedisScript<Long> SWEEP = new DefaultRedisScript<>("""
            local stale = redis.call('ZRANGEBYSCORE', KEYS[2], '-inf', '(' .. ARGV[1])
            for _, id in ipairs(stale) do
              redis.call('ZREM', KEYS[1], id)
              redis.call('ZREM', KEYS[2], id)
            end
            return #stale
            """, Long.class);

    public record Nearby(UUID riderId, double distanceKm) {
    }

    public record Position(double lat, double lng, long lastSeenMillis) {
    }

    private final StringRedisTemplate redis;

    RiderLocations(StringRedisTemplate redis) {
        this.redis = redis;
    }

    void ping(UUID riderId, double lat, double lng) {
        redis.execute(PING, List.of(GEO, SEEN), Double.toString(lng), Double.toString(lat),
                riderId.toString(), Long.toString(System.currentTimeMillis()));
    }

    /** Empty when the rider is offline. */
    public java.util.Optional<Position> position(UUID riderId) {
        removeSilent();
        Double seen = redis.opsForZSet().score(SEEN, riderId.toString());
        List<Point> points = redis.opsForGeo().position(GEO, riderId.toString());
        if (seen == null || points == null || points.isEmpty() || points.get(0) == null) {
            return java.util.Optional.empty();
        }
        Point p = points.get(0);
        return java.util.Optional.of(new Position(p.getY(), p.getX(), seen.longValue()));
    }

    /** Online riders around a point, nearest first. Dispatch will use this. */
    public List<Nearby> nearby(double lat, double lng, double radiusKm, int limit) {
        removeSilent();
        var results = redis.opsForGeo().search(GEO,
                GeoReference.fromCoordinate(new Point(lng, lat)),
                new Distance(radiusKm, Metrics.KILOMETERS),
                GeoSearchCommandArgs.newGeoSearchArgs().includeDistance().sortAscending().limit(limit));
        if (results == null) {
            return List.of();
        }
        return results.getContent().stream()
                .map(r -> new Nearby(UUID.fromString(r.getContent().getName()), r.getDistance().getValue()))
                .toList();
    }

    private void removeSilent() {
        long cutoff = System.currentTimeMillis() - OFFLINE_AFTER.toMillis();
        redis.execute(SWEEP, List.of(GEO, SEEN), Long.toString(cutoff));
    }
}
