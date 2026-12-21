CREATE TABLE users (
    id            UUID PRIMARY KEY,
    role          VARCHAR(20)  NOT NULL CHECK (role IN ('CUSTOMER', 'RESTAURANT', 'RIDER', 'ADMIN')),
    email         VARCHAR(255) UNIQUE,
    password_hash VARCHAR(100),
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now()
);
