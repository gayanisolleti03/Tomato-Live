-- The dispatch queue. A row means "this order still needs a rider".
CREATE TABLE dispatch_jobs (
    order_id        UUID        PRIMARY KEY REFERENCES orders (id),
    next_attempt_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX dispatch_jobs_due_idx ON dispatch_jobs (next_attempt_at);

CREATE TABLE offers (
    id         UUID        PRIMARY KEY,
    order_id   UUID        NOT NULL REFERENCES orders (id),
    rider_id   UUID        NOT NULL REFERENCES users (id),
    status     VARCHAR(10) NOT NULL CHECK (status IN ('PENDING', 'ACCEPTED', 'EXPIRED')),
    expires_at TIMESTAMPTZ NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
-- The database itself guarantees one live offer, and one winner, per order.
CREATE UNIQUE INDEX offers_one_live_per_order ON offers (order_id) WHERE status IN ('PENDING', 'ACCEPTED');
CREATE INDEX offers_rider_idx ON offers (rider_id, status);
CREATE INDEX orders_rider_idx ON orders (rider_id, status);

-- Orders that were already READY before dispatch existed.
INSERT INTO dispatch_jobs (order_id) SELECT id FROM orders WHERE status = 'READY' AND rider_id IS NULL;
