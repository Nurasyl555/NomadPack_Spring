CREATE TABLE expedition_trip (
    id                 UUID           PRIMARY KEY,
    owner_id           UUID           NOT NULL,
    name               VARCHAR(160)   NOT NULL,
    destination        VARCHAR(160)   NOT NULL,
    season             VARCHAR(16)    NOT NULL,
    min_temperature_c  INTEGER        NOT NULL,
    max_weight_grams   INTEGER        NOT NULL CHECK (max_weight_grams > 0),
    budget             NUMERIC(12, 2) NOT NULL CHECK (budget >= 0),
    status             VARCHAR(32)    NOT NULL,
    favorite           BOOLEAN        NOT NULL DEFAULT FALSE,
    version            BIGINT         NOT NULL DEFAULT 0,
    created_at         TIMESTAMPTZ    NOT NULL DEFAULT now()
);

CREATE INDEX idx_expedition_trip_owner ON expedition_trip (owner_id);
CREATE INDEX idx_expedition_trip_status ON expedition_trip (status);

-- gear_item_id указывает на каталог (другой сервис, другая БД), поэтому внешнего ключа нет.
-- Вес, название и цена хранятся как снимок на момент добавления в рюкзак.
CREATE TABLE loadout_item (
    id                 UUID           PRIMARY KEY,
    trip_id            UUID           NOT NULL REFERENCES expedition_trip (id) ON DELETE CASCADE,
    gear_item_id       BIGINT         NOT NULL,
    name               VARCHAR(160)   NOT NULL,
    category           VARCHAR(64)    NOT NULL,
    weight_grams       INTEGER        NOT NULL,
    min_temperature_c  INTEGER        NOT NULL,
    rental_price       NUMERIC(12, 2) NOT NULL,
    quantity           INTEGER        NOT NULL CHECK (quantity > 0),
    source             VARCHAR(10)    NOT NULL,
    CONSTRAINT uq_loadout_trip_gear UNIQUE (trip_id, gear_item_id)
);
