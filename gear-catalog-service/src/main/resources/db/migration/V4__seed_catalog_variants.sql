-- Twelve gear families, each offered in nine model variants.
INSERT INTO gear_item (name, category, weight_grams, min_temperature_c, rental_price,
                       season, waterproof_rating, volume_liters, wear_percent)
SELECT label || ' ' || model, category, grams + 15 * model, temp, price + model * 25,
       season, protection, liters + model * 0.05, (model - 1) * 5
FROM (VALUES
    ('Палатка штормовая','TENT',2350,-25,4100,'EXTREME','WATERPROOF',10),
    ('Палатка треккинговая','TENT',1800,0,3000,'SUMMER','WATERPROOF',7),
    ('Спальник пуховый','SLEEPING_BAG',1250,-15,2400,'WINTER','RESISTANT',8),
    ('Спальник летний','SLEEPING_BAG',750,5,1400,'SUMMER','NONE',5),
    ('Куртка мембранная','CLOTHING',480,-5,1300,'ALL_SEASON','WATERPROOF',2),
    ('Варежки утеплённые','CLOTHING',120,-25,450,'WINTER','RESISTANT',0.5),
    ('Фонарь налобный','GADGET',85,-10,600,'ALL_SEASON','RESISTANT',0.2),
    ('Навигатор','GADGET',180,-20,1800,'EXTREME','WATERPROOF',0.4),
    ('Котелок походный','KITCHEN',320,-10,500,'ALL_SEASON','NONE',1.5),
    ('Горелка газовая','KITCHEN',220,0,750,'SUMMER','NONE',0.7),
    ('Аптечка герметичная','FIRST_AID',350,-15,600,'ALL_SEASON','WATERPROOF',1),
    ('Рюкзак экспедиционный','BACKPACK',1450,-20,2300,'EXTREME','RESISTANT',60)
) AS family(label, category, grams, temp, price, season, protection, liters)
CROSS JOIN generate_series(1,9) AS variants(model);
