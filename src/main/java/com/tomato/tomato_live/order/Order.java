package com.tomato.tomato_live.order;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import jakarta.persistence.*;

@Entity
@Table(name = "orders")
public class Order {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    private UUID customerId;
    private UUID restaurantId;
    private UUID riderId;

    @Enumerated(EnumType.STRING)
    private OrderStatus status = OrderStatus.PLACED;

    private BigDecimal total;
    private boolean paid;
    private Double deliveryLat;
    private Double deliveryLng;
    private String idempotencyKey;
    private String requestHash;
    private Instant createdAt = Instant.now();

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "order_items", joinColumns = @JoinColumn(name = "order_id"))
    private List<OrderItem> items = new ArrayList<>();

    protected Order() {
    }

    Order(UUID customerId, UUID restaurantId, BigDecimal total, List<OrderItem> items,
            Double deliveryLat, Double deliveryLng, String idempotencyKey, String requestHash) {
        this.customerId = customerId;
        this.restaurantId = restaurantId;
        this.total = total;
        this.items.addAll(items);
        this.deliveryLat = deliveryLat;
        this.deliveryLng = deliveryLng;
        this.idempotencyKey = idempotencyKey;
        this.requestHash = requestHash;
    }

    public UUID getId() { return id; }
    public UUID getCustomerId() { return customerId; }
    public UUID getRestaurantId() { return restaurantId; }
    public UUID getRiderId() { return riderId; }
    public OrderStatus getStatus() { return status; }
    public BigDecimal getTotal() { return total; }
    public boolean isPaid() { return paid; }
    public String getRequestHash() { return requestHash; }
    public Instant getCreatedAt() { return createdAt; }
    public List<OrderItem> getItems() { return items; }
}
