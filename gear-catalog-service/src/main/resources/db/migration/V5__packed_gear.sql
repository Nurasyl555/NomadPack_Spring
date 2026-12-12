CREATE TABLE packed_order (
    rental_order_id UUID PRIMARY KEY,
    expedition_id UUID NOT NULL
);

CREATE TABLE packed_gear (
    rental_order_id UUID NOT NULL REFERENCES packed_order,
    gear_item_id BIGINT NOT NULL,
    quantity INTEGER NOT NULL CHECK (quantity > 0),
    PRIMARY KEY (rental_order_id, gear_item_id)
);
CREATE INDEX packed_gear_item_idx ON packed_gear (gear_item_id);
