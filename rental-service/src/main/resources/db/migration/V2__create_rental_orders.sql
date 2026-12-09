CREATE TABLE rental_order (
    id UUID PRIMARY KEY,
    expedition_id UUID NOT NULL UNIQUE,
    owner_id UUID NOT NULL,
    status VARCHAR(32) NOT NULL CHECK (status IN ('CONFIRMED', 'REJECTED', 'CANCELLED')),
    budget_limit NUMERIC(12, 2) NOT NULL CHECK (budget_limit >= 0),
    total_amount NUMERIC(12, 2) NOT NULL CHECK (total_amount >= 0),
    payment_token VARCHAR(120),
    payment_reference VARCHAR(120),
    rejection_reason VARCHAR(255),
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_rental_order_owner ON rental_order (owner_id);
CREATE INDEX idx_rental_order_status ON rental_order (status);

CREATE TABLE rental_order_line (
    id UUID PRIMARY KEY,
    order_id UUID NOT NULL REFERENCES rental_order (id) ON DELETE CASCADE,
    gear_item_id BIGINT NOT NULL,
    gear_name VARCHAR(160) NOT NULL,
    quantity INTEGER NOT NULL CHECK (quantity > 0),
    unit_price NUMERIC(12, 2) NOT NULL CHECK (unit_price >= 0),
    line_total NUMERIC(12, 2) NOT NULL CHECK (line_total >= 0)
);

CREATE INDEX idx_rental_order_line_order ON rental_order_line (order_id);
