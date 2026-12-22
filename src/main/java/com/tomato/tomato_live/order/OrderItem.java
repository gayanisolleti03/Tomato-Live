package com.tomato.tomato_live.order;

import java.math.BigDecimal;

import jakarta.persistence.Embeddable;

@Embeddable
public record OrderItem(String name, int quantity, BigDecimal price) {
}
