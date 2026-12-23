CREATE TABLE payment_events (
    id          VARCHAR(100)  PRIMARY KEY,
    order_id    UUID          NOT NULL REFERENCES orders (id),
    amount      NUMERIC(12,2) NOT NULL,
    received_at TIMESTAMPTZ   NOT NULL DEFAULT now()
);
