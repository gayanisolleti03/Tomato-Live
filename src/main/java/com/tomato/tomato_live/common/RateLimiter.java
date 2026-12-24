package com.tomato.tomato_live.common;

import java.time.Duration;
import java.util.List;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/** Allows a fixed number of calls per key in each one minute window, counted in Redis. */
@Component
public class RateLimiter {

    private static final Duration WINDOW = Duration.ofMinutes(1);

    /** Adds one and, on the first call, starts the timer. A script, so both happen together. */
    private static final DefaultRedisScript<Long> COUNT = new DefaultRedisScript<>("""
            local n = redis.call('INCR', KEYS[1])
            if n == 1 then redis.call('EXPIRE', KEYS[1], ARGV[1]) end
            return n
            """, Long.class);

    private final StringRedisTemplate redis;

    RateLimiter(StringRedisTemplate redis) {
        this.redis = redis;
    }

    /** Throws 429 once the key has been used more than limit times in the current window. */
    public void check(String key, int limit) {
        Long used = redis.execute(COUNT, List.of("rate:" + key), Long.toString(WINDOW.toSeconds()));
        if (used != null && used > limit) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "RATE_LIMITED",
                    "Too many requests. Try again in a minute");
        }
    }
}
