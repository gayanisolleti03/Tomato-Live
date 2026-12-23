package com.tomato.tomato_live.tracking;

import java.util.UUID;

import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import com.tomato.tomato_live.auth.Role;
import com.tomato.tomato_live.order.OrderService;

@RestController
public class TrackingController {

    private final OrderService orders;
    private final TrackingService tracking;

    TrackingController(OrderService orders, TrackingService tracking) {
        this.orders = orders;
        this.tracking = tracking;
    }

    /** Server-Sent Events: one "update" event per second until delivered or cancelled. */
    @GetMapping(path = "/api/orders/{id}/track", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    ResponseEntity<SseEmitter> track(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        // Throws 404 for someone else's order.
        orders.requireAccess(UUID.fromString(jwt.getSubject()), Role.valueOf(jwt.getClaimAsString("role")), id);
        return ResponseEntity.ok()
                .header("X-Accel-Buffering", "no") // ask proxies not to hold events back
                .body(tracking.subscribe(id));
    }
}
