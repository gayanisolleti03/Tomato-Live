package com.tomato.tomato_live.order;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.tomato.tomato_live.auth.Role;
import com.tomato.tomato_live.auth.UserRepository;
import com.tomato.tomato_live.common.ApiException;
import com.tomato.tomato_live.dispatch.DispatchQueue;

@Service
public class OrderService {

    record Created(Order order, boolean isNew) {
    }

    private final OrderRepository orders;
    private final UserRepository users;

    private final DispatchQueue dispatch;

    OrderService(OrderRepository orders, UserRepository users, DispatchQueue dispatch) {
        this.dispatch = dispatch;
        this.orders = orders;
        this.users = users;
    }

    // Deliberately not @Transactional: after a duplicate-key error we must read in a new transaction.
    Created create(UUID customerId, String key, OrderDtos.CreateOrder request) {
        if (key == null || key.isBlank() || key.length() > 100) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "IDEMPOTENCY_KEY_REQUIRED",
                    "Send an Idempotency-Key header of 1 to 100 characters");
        }
        String hash = sha256(request.toString());
        var existing = orders.findByCustomerIdAndIdempotencyKey(customerId, key);
        if (existing.isPresent()) {
            return replay(existing.get(), hash);
        }

        users.findById(request.restaurantId())
                .filter(u -> u.getRole() == Role.RESTAURANT)
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "UNKNOWN_RESTAURANT",
                        "No restaurant has this id"));

        List<OrderItem> items = request.items() == null ? List.of() : request.items().stream()
                .map(i -> new OrderItem(i.name(), i.quantity(), i.price()))
                .toList();
        BigDecimal total = items.isEmpty() ? request.total() : items.stream()
                .map(i -> i.price().multiply(BigDecimal.valueOf(i.quantity())))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        if (total == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Send items or a total");
        }

        var location = request.deliveryLocation();
        Order order = new Order(customerId, request.restaurantId(), total, items,
                location == null ? null : location.lat(), location == null ? null : location.lng(), key, hash);
        try {
            return new Created(orders.saveAndFlush(order), true);
        } catch (DataIntegrityViolationException e) {
            // Another request with the same key inserted first. The unique constraint decided the winner.
            Order winner = orders.findByCustomerIdAndIdempotencyKey(customerId, key).orElseThrow(() -> e);
            return replay(winner, hash);
        }
    }

    private Created replay(Order order, String hash) {
        if (!order.getRequestHash().equals(hash)) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "IDEMPOTENCY_KEY_REUSED",
                    "This Idempotency-Key was used for a different order");
        }
        return new Created(order, false);
    }

    @Transactional(readOnly = true)
    Order get(UUID userId, Role role, UUID orderId) {
        // Someone else's order looks the same as a missing one.
        return orders.findById(orderId)
                .filter(o -> mayAccess(userId, role, o))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Order not found"));
    }

    /** Used by tracking: throws 404 unless this user may see the order. */
    public void requireAccess(UUID userId, Role role, UUID orderId) {
        get(userId, role, orderId);
    }

    @Transactional
    Order changeStatus(UUID userId, Role role, UUID orderId, OrderStatus to) {
        Order order = get(userId, role, orderId);
        OrderStatus from = order.getStatus();
        if (!from.canMoveTo(to)) {
            throw new ApiException(HttpStatus.CONFLICT, "ILLEGAL_TRANSITION",
                    "An order cannot move from " + from + " to " + to);
        }
        if (!OrderRules.roleMay(role, from, to)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN", "You are not allowed to do this");
        }
        if (to == OrderStatus.ACCEPTED && !order.isPaid()) {
            throw new ApiException(HttpStatus.CONFLICT, "PAYMENT_REQUIRED",
                    "The order can be accepted only after payment succeeds");
        }
        if (orders.moveStatus(orderId, from, to) == 0) {
            throw new ApiException(HttpStatus.CONFLICT, "ORDER_CHANGED",
                    "The order changed at the same time; read it again");
        }
        if (to == OrderStatus.READY) {
            dispatch.enqueue(orderId); // the worker finds a rider; the request does not wait
        }
        return orders.findById(orderId).orElseThrow();
    }

    private static boolean mayAccess(UUID userId, Role role, Order order) {
        return switch (role) {
            case ADMIN -> true;
            case CUSTOMER -> userId.equals(order.getCustomerId());
            case RESTAURANT -> userId.equals(order.getRestaurantId());
            case RIDER -> userId.equals(order.getRiderId());
        };
    }

    private static String sha256(String text) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
