--liquibase formatted sql

--changeset gusev:ordering-003-drop-catalog-fk
ALTER TABLE order_items DROP CONSTRAINT IF EXISTS order_items_product_fk;
