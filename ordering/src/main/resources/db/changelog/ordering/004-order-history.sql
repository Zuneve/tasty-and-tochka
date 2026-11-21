--liquibase formatted sql

--changeset gusev:ordering-004-order-history
CREATE TABLE order_outbox (
    sequence BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    order_id UUID NOT NULL REFERENCES orders (id),
    payload TEXT NOT NULL
);

CREATE TABLE order_history (
    sequence BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    event_id UUID NOT NULL UNIQUE,
    order_id UUID NOT NULL REFERENCES orders (id),
    payload TEXT NOT NULL
);

CREATE INDEX order_history_order_idx ON order_history (order_id, sequence);
