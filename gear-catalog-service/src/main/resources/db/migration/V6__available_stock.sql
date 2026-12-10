-- Initial demonstration inventory: 100 free units per catalog entry.
ALTER TABLE gear_item ADD COLUMN available_quantity INTEGER NOT NULL DEFAULT 100
    CHECK (available_quantity >= 0);

-- Include reservations already recorded before this migration.
UPDATE gear_item g SET available_quantity = greatest(0, 100 - r.reserved)
FROM (SELECT gear_item_id, sum(quantity) AS reserved FROM packed_gear GROUP BY gear_item_id) r
WHERE g.id = r.gear_item_id;
