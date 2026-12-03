CREATE TABLE products (
    id UUID PRIMARY KEY,
    sku VARCHAR(32) NOT NULL,
    name VARCHAR(120) NOT NULL,
    balance INTEGER NOT NULL CHECK (balance >= 0),
    CONSTRAINT uq_product_sku UNIQUE (sku)
);

CREATE TABLE movements (
    id UUID PRIMARY KEY,
    product_id UUID NOT NULL REFERENCES products(id),
    client_key VARCHAR(64) NOT NULL,
    direction VARCHAR(3) NOT NULL CHECK (direction IN ('IN', 'OUT')),
    quantity INTEGER NOT NULL CHECK (quantity > 0),
    balance_after INTEGER NOT NULL CHECK (balance_after >= 0),
    created_at TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    CONSTRAINT uq_movement_client_key UNIQUE (product_id, client_key)
);

CREATE INDEX ix_movement_history ON movements (product_id, created_at DESC, id DESC);
