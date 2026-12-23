package com.tomato.tomato_live.payment;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import com.tomato.tomato_live.common.ApiException;

import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

@RestController
public class PaymentController {

    record Data(UUID orderId, BigDecimal amount) {
    }

    record Event(String id, String type, Data data) {
    }

    private final PaymentService service;
    private final JsonMapper json;
    private final String secret;

    PaymentController(PaymentService service, JsonMapper json,
            @Value("${app.webhook-secret}") String secret) {
        this.service = service;
        this.json = json;
        this.secret = secret;
    }

    /** No login token: the signature proves who sent it. */
    @SecurityRequirements
    @PostMapping("/api/payments/webhook")
    Map<String, Boolean> webhook(@RequestHeader(name = "X-Signature", required = false) String signature,
            @io.swagger.v3.oas.annotations.parameters.RequestBody(content = @Content(
                    mediaType = "application/json", schema = @Schema(type = "object"),
                    examples = @ExampleObject("{\"id\":\"evt_1\",\"type\":\"payment.succeeded\","
                            + "\"data\":{\"order_id\":\"00000000-0000-0000-0000-000000000000\",\"amount\":500}}")))
            @RequestBody byte[] body) {
        // The signature covers the exact bytes received, so check it before reading the JSON.
        if (!WebhookSignature.isValid(secret, signature, body, Instant.now().getEpochSecond())) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_SIGNATURE",
                    "The signature is missing, wrong or too old");
        }
        Event event = parse(body);
        if (!"payment.succeeded".equals(event.type())) {
            return Map.of("processed", false);
        }
        if (event.id() == null || event.id().isBlank() || event.id().length() > 100
                || event.data() == null || event.data().orderId() == null || event.data().amount() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                    "Send id, data.order_id and data.amount");
        }
        return Map.of("processed",
                service.paymentSucceeded(event.id(), event.data().orderId(), event.data().amount()));
    }

    private Event parse(byte[] body) {
        try {
            Event event = json.readValue(body, Event.class);
            if (event != null) {
                return event;
            }
        } catch (JacksonException e) {
            // handled below
        }
        throw new ApiException(HttpStatus.BAD_REQUEST, "BAD_REQUEST", "The body is not a valid event");
    }
}
