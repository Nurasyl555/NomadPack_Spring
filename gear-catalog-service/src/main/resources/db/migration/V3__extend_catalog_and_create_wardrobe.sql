ALTER TABLE gear_item
    ADD COLUMN season TEXT NOT NULL DEFAULT 'ALL_SEASON'
        CHECK (season IN ('WINTER','SUMMER','EXTREME','ALL_SEASON')),
    ADD COLUMN waterproof_rating TEXT NOT NULL DEFAULT 'NONE'
        CHECK (waterproof_rating IN ('NONE','RESISTANT','WATERPROOF')),
    ADD COLUMN volume_liters NUMERIC(8,2) NOT NULL DEFAULT 0 CHECK (volume_liters >= 0),
    ADD COLUMN wear_percent INTEGER NOT NULL DEFAULT 0 CHECK (wear_percent BETWEEN 0 AND 100);

UPDATE gear_item SET season = 'WINTER', waterproof_rating = 'RESISTANT', volume_liters = 12
WHERE id = 1 AND name = 'Зимний спальник';

CREATE TABLE wardrobe_item (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    owner_id UUID NOT NULL,
    gear_item_id BIGINT NOT NULL REFERENCES gear_item(id),
    UNIQUE (owner_id, gear_item_id)
);
CREATE INDEX wardrobe_gear_idx ON wardrobe_item (gear_item_id);
