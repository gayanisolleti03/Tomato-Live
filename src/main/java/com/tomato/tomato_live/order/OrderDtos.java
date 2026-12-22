package com.tomato.tomato_live.order;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

/** Request and response bodies. JSON names are snake_case. */
final class OrderDtos {

    private OrderDtos() {
    }

    record Item(@NotBlank @Size(max = 100) String name,
            @Min(1) @Max(100) int quantity,
            @NotNull @Positive @Digits(integer = 5, fraction = 2) BigDecimal price) {
    }

    record Location(@NotNull @DecimalMin("-85") @DecimalMax("85") Double lat,
            @NotNull @DecimalMin("-180") @DecimalMax("180") Double lng) {
    }

    /** Send items (total is calculated) or, without items, a total. */
    record CreateOrder(@NotNull UUID restaurantId,
            @Size(max = 50) List<@NotNull @Valid Item> items,
            @Positive @Digits(integer = 8, fraction = 2) BigDecimal total,
            @Valid Location deliveryLocation) {
    }

    record ChangeStatus(@NotNull OrderStatus status) {
    }

    record OrderView(UUID id, OrderStatus status, BigDecimal total, boolean paid,
            UUID customerId, UUID restaurantId, UUID riderId, Instant createdAt) {

        static OrderView of(Order o) {
            return new OrderView(o.getId(), o.getStatus(), o.getTotal(), o.isPaid(),
                    o.getCustomerId(), o.getRestaurantId(), o.getRiderId(), o.getCreatedAt());
        }
    }
}
