CREATE TABLE orders (
    id              UUID PRIMARY KEY,
    customer_id     UUID          NOT NULL REFERENCES users (id),
    restaurant_id   UUID          NOT NULL REFERENCES users (id),
    rider_id        UUID          REFERENCES users (id),
    status          VARCHAR(20)   NOT NULL
        CHECK (status IN ('PLACED', 'ACCEPTED', 'READY', 'PICKED_UP', 'DELIVERED', 'CANCELLED')),
    total           NUMERIC(12,2) NOT NULL CHECK (total > 0),
    paid            BOOLEAN       NOT NULL DEFAULT FALSE,
    delivery_lat    DOUBLE PRECISION,
    delivery_lng    DOUBLE PRECISION,
    idempotency_key VARCHAR(100)  NOT NULL,
    request_hash    VARCHAR(64)   NOT NULL,
    created_at      TIMESTAMPTZ   NOT NULL DEFAULT now(),
    UNIQUE (customer_id, idempotency_key)
);

CREATE TABLE order_items (
    order_id UUID          NOT NULL REFERENCES orders (id),
    name     VARCHAR(100)  NOT NULL,
    quantity INTEGER       NOT NULL,
    price    NUMERIC(12,2) NOT NULL
);
CREATE INDEX order_items_order_idx ON order_items (order_id);
