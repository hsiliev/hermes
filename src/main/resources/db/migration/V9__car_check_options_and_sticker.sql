-- V9: per-car choice of Sofia checks, and the electronic parking-zone sticker check.
ALTER TABLE cars ADD COLUMN IF NOT EXISTS skip_sofia_checks BOOLEAN DEFAULT FALSE NOT NULL;
ALTER TABLE cars ADD COLUMN IF NOT EXISTS zone_sticker BOOLEAN DEFAULT FALSE NOT NULL;
ALTER TABLE car_statuses ADD COLUMN IF NOT EXISTS sticker_status INT;
ALTER TABLE car_statuses ADD COLUMN IF NOT EXISTS sticker_failure_count INT NOT NULL DEFAULT 0;
ALTER TABLE car_statuses ADD COLUMN IF NOT EXISTS last_sticker_error VARCHAR(2000);
ALTER TABLE car_statuses ADD COLUMN IF NOT EXISTS sticker_notified_invalid BOOLEAN DEFAULT FALSE;
ALTER TABLE car_statuses ADD COLUMN IF NOT EXISTS sticker_failing_since TIMESTAMP;
ALTER TABLE car_statuses ADD COLUMN IF NOT EXISTS sticker_expiry_date TIMESTAMP;
