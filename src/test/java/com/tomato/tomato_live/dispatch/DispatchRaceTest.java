package com.tomato.tomato_live.dispatch;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import com.tomato.tomato_live.common.ApiException;

/** Runs against the real PostgreSQL from docker compose, because the locks are what is being tested. */
@SpringBootTest
class DispatchRaceTest {

    @Autowired
    OfferService offers;

    @Autowired
    JdbcTemplate jdbc;

    private final List<UUID> users = new ArrayList<>();
    private final List<UUID> orders = new ArrayList<>();

    @AfterEach
    void cleanUp() {
        orders.forEach(id -> {
            jdbc.update("DELETE FROM offers WHERE order_id = ?", id);
            jdbc.update("DELETE FROM orders WHERE id = ?", id);
        });
        users.forEach(id -> jdbc.update("DELETE FROM users WHERE id = ?", id));
    }

    @Test
    void aLateRiderCannotTakeAnOrderOfferedToSomeoneElse() throws Exception {
        UUID slow = user("RIDER", 2);
        UUID next = user("RIDER", 2);
        UUID order = readyOrder();
        UUID oldOffer = offer(order, slow, "EXPIRED", -5);
        UUID newOffer = offer(order, next, "PENDING", 30);

        int winners = race(List.of(() -> offers.accept(slow, oldOffer), () -> offers.accept(next, newOffer)));

        assertEquals(1, winners);
        assertEquals(next, jdbc.queryForObject("SELECT rider_id FROM orders WHERE id = ?", UUID.class, order));
    }

    @Test
    void onlyOneLiveOfferCanExistForAnOrder() throws Exception {
        UUID order = readyOrder();
        List<Callable<Object>> inserts = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            UUID rider = user("RIDER", 2);
            inserts.add(() -> offer(order, rider, "PENDING", 30));
        }

        assertEquals(1, race(inserts));
    }

    @Test
    void aRiderNeverGoesOverCapacity() throws Exception {
        UUID rider = user("RIDER", 2);
        List<Callable<Object>> accepts = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            UUID offerId = offer(readyOrder(), rider, "PENDING", 30);
            accepts.add(() -> offers.accept(rider, offerId));
        }

        assertEquals(2, race(accepts));
        assertEquals(2, jdbc.queryForObject("SELECT count(*) FROM orders WHERE rider_id = ?", Integer.class, rider));
    }

    @Test
    void anOfferCannotBeAcceptedAfterTheWindow() {
        UUID rider = user("RIDER", 2);
        UUID offerId = offer(readyOrder(), rider, "PENDING", -1);

        ApiException error = assertThrows(ApiException.class, () -> offers.accept(rider, offerId));

        assertEquals("OFFER_EXPIRED", error.getCode());
    }

    /** Starts every task at the same moment and returns how many succeeded. */
    private static int race(List<Callable<Object>> tasks) throws Exception {
        var pool = Executors.newFixedThreadPool(tasks.size());
        var start = new CountDownLatch(1);
        List<Future<Object>> results = new ArrayList<>();
        for (Callable<Object> task : tasks) {
            results.add(pool.submit(() -> {
                start.await();
                return task.call();
            }));
        }
        start.countDown();
        int succeeded = 0;
        for (Future<Object> result : results) {
            try {
                result.get();
                succeeded++;
            } catch (ExecutionException refused) {
                // the losers of the race are expected to fail
            }
        }
        pool.shutdown();
        return succeeded;
    }

    private UUID user(String role, Integer capacity) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO users (id, role, capacity) VALUES (?, ?, ?)", id, role, capacity);
        users.add(id);
        return id;
    }

    private UUID readyOrder() {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO orders (id, customer_id, restaurant_id, status, total, paid, idempotency_key, "
                + "request_hash) VALUES (?, ?, ?, 'READY', 500, TRUE, ?, 'test')",
                id, user("CUSTOMER", null), user("RESTAURANT", null), id.toString());
        orders.add(id);
        return id;
    }

    private UUID offer(UUID order, UUID rider, String status, int secondsLeft) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO offers (id, order_id, rider_id, status, expires_at) "
                + "VALUES (?, ?, ?, ?, clock_timestamp() + ? * interval '1 second')",
                id, order, rider, status, secondsLeft);
        return id;
    }
}
