package com.tomato.tomato_live.order;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import com.tomato.tomato_live.auth.Role;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/orders")
public class OrderController {

    private final OrderService service;

    OrderController(OrderService service) {
        this.service = service;
    }

    /** 201 for a new order, 200 when the same Idempotency-Key is sent again. */
    @PostMapping
    @PreAuthorize("hasRole('CUSTOMER')")
    ResponseEntity<OrderDtos.OrderView> create(@AuthenticationPrincipal Jwt jwt,
            @RequestHeader(name = "Idempotency-Key", required = false) String key,
            @Valid @RequestBody OrderDtos.CreateOrder request) {
        var result = service.create(userId(jwt), key, request);
        return ResponseEntity.status(result.isNew() ? HttpStatus.CREATED : HttpStatus.OK)
                .body(OrderDtos.OrderView.of(result.order()));
    }

    @GetMapping("/{id}")
    OrderDtos.OrderView get(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return OrderDtos.OrderView.of(service.get(userId(jwt), role(jwt), id));
    }

    @PostMapping("/{id}/status")
    OrderDtos.OrderView changeStatus(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
            @Valid @RequestBody OrderDtos.ChangeStatus request) {
        return OrderDtos.OrderView.of(service.changeStatus(userId(jwt), role(jwt), id, request.status()));
    }

    private static UUID userId(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }

    private static Role role(Jwt jwt) {
        return Role.valueOf(jwt.getClaimAsString("role"));
    }
}
