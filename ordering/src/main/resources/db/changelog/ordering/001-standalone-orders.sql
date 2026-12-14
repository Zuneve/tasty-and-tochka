--liquibase formatted sql

--changeset gusev:ordering-001-standalone-tables
--preconditions onFail:MARK_RAN
--precondition-sql-check expectedResult:0 SELECT count(*) FROM information_schema.tables WHERE table_schema = current_schema() AND table_name = 'orders'
CREATE TABLE orders (
    id UUID PRIMARY KEY,
    status VARCHAR(16) NOT NULL DEFAULT 'CREATED',
    total_price_in_kopecks BIGINT NOT NULL CHECK (total_price_in_kopecks >= 0),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT orders_version_nonnegative CHECK (version >= 0),
    CONSTRAINT orders_status_valid CHECK (status IN ('CREATED', 'PREPARING', 'READY', 'COMPLETED', 'CANCELLED'))
);

CREATE TABLE order_items (
    order_id UUID NOT NULL REFERENCES orders (id) ON DELETE CASCADE,
    product_id UUID NOT NULL,
    product_name TEXT NOT NULL CHECK (product_name ~ '[^[:space:]]'),
    unit_price_in_kopecks BIGINT NOT NULL CHECK (unit_price_in_kopecks >= 0),
    quantity INTEGER NOT NULL CHECK (quantity BETWEEN 1 AND 99),
    PRIMARY KEY (order_id, product_id)
);

CREATE INDEX order_items_product_id_idx ON order_items (product_id);
