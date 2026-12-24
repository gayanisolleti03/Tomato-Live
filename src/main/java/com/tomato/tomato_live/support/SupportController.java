package com.tomato.tomato_live.support;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import com.tomato.tomato_live.auth.Role;
import com.tomato.tomato_live.common.ApiException;
import com.tomato.tomato_live.common.RateLimiter;
import com.tomato.tomato_live.order.OrderService;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

@RestController
public class SupportController {

    record Question(@NotBlank @Size(max = 500) String question, UUID orderId) {
    }

    /** status and delayReason always come from the database; only the wording may come from the model. */
    record Answer(UUID orderId, String status, DelayReason delayReason, String answer, String source) {
    }

    private final OrderService orders;
    private final FactsReader facts;
    private final LlmClient llm;

    private final RateLimiter rateLimiter;

    SupportController(OrderService orders, FactsReader facts, LlmClient llm, RateLimiter rateLimiter) {
        this.rateLimiter = rateLimiter;
        this.orders = orders;
        this.facts = facts;
        this.llm = llm;
    }

    @PostMapping("/api/support/ask")
    @PreAuthorize("hasAnyRole('CUSTOMER', 'ADMIN')")
    Answer ask(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody Question request) {
        UUID userId = UUID.fromString(jwt.getSubject());
        // Each model call costs money or free quota.
        rateLimiter.check("support:" + userId, 10);
        UUID orderId = request.orderId() != null ? request.orderId()
                : facts.latestOrderOf(userId).stream().findFirst().orElseThrow(() ->
                        new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "You have no orders yet"));
        // Throws 404 for someone else's order, before the model sees anything.
        orders.requireAccess(userId, Role.valueOf(jwt.getClaimAsString("role")), orderId);

        OrderFacts order = facts.read(orderId);
        var fromModel = llm.answer(request.question(), () -> order);
        return new Answer(orderId, order.status(), order.delayReason(),
                fromModel.orElseGet(() -> plainAnswer(order)), fromModel.isPresent() ? "llm" : "rules");
    }

    /** For operations staff: every unfinished order that is late, with its reason. */
    @GetMapping("/api/admin/delays")
    @PreAuthorize("hasRole('ADMIN')")
    List<OrderFacts> delays() {
        return facts.activeOrders().stream()
                .map(facts::read)
                .filter(f -> f.delayReason() != DelayReason.NONE)
                .toList();
    }

    /** Used when no model is available, so the endpoint always works. */
    private static String plainAnswer(OrderFacts f) {
        String text = "Your order status is " + f.status() + ". ";
        if (f.delayReason() != DelayReason.NONE) {
            text += f.delayExplanation();
        } else if (f.etaMinutes() != null) {
            text += "Estimated arrival in about " + f.etaMinutes() + " minutes.";
        }
        return text.trim();
    }
}
