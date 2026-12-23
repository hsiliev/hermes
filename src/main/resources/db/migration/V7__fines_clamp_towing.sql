-- V7: Sofia Traffic checks per car: fines (daily), wheel clamp and towing (every two hours).
ALTER TABLE car_statuses ADD COLUMN IF NOT EXISTS fines_status INT;
ALTER TABLE car_statuses ADD COLUMN IF NOT EXISTS fines_failure_count INT NOT NULL DEFAULT 0;
ALTER TABLE car_statuses ADD COLUMN IF NOT EXISTS last_fines_error VARCHAR(2000);
ALTER TABLE car_statuses ADD COLUMN IF NOT EXISTS fines_notified_invalid BOOLEAN DEFAULT FALSE;
ALTER TABLE car_statuses ADD COLUMN IF NOT EXISTS fines_failing_since TIMESTAMP;
ALTER TABLE car_statuses ADD COLUMN IF NOT EXISTS fines_description VARCHAR(2000);
ALTER TABLE car_statuses ADD COLUMN IF NOT EXISTS clamp_status INT;
ALTER TABLE car_statuses ADD COLUMN IF NOT EXISTS clamp_failure_count INT NOT NULL DEFAULT 0;
ALTER TABLE car_statuses ADD COLUMN IF NOT EXISTS last_clamp_error VARCHAR(2000);
ALTER TABLE car_statuses ADD COLUMN IF NOT EXISTS clamp_notified_invalid BOOLEAN DEFAULT FALSE;
ALTER TABLE car_statuses ADD COLUMN IF NOT EXISTS clamp_failing_since TIMESTAMP;
ALTER TABLE car_statuses ADD COLUMN IF NOT EXISTS clamp_description VARCHAR(2000);
ALTER TABLE car_statuses ADD COLUMN IF NOT EXISTS towing_status INT;
ALTER TABLE car_statuses ADD COLUMN IF NOT EXISTS towing_failure_count INT NOT NULL DEFAULT 0;
ALTER TABLE car_statuses ADD COLUMN IF NOT EXISTS last_towing_error VARCHAR(2000);
ALTER TABLE car_statuses ADD COLUMN IF NOT EXISTS towing_notified_invalid BOOLEAN DEFAULT FALSE;
ALTER TABLE car_statuses ADD COLUMN IF NOT EXISTS towing_failing_since TIMESTAMP;
ALTER TABLE car_statuses ADD COLUMN IF NOT EXISTS towing_description VARCHAR(2000);
