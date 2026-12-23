-- Flyway migration to align DB with new CarStatus model (Status enums + failure/error fields)
-- Target DB: H2
-- Note: V1 creates the table as "car_statuses" (plural). All statements are idempotent.
-- Legacy boolean backfill is handled by V3 which guards column existence via INFORMATION_SCHEMA.

-- Add status columns (store enum ORDINAL as INT to match JPA default without @Enumerated)
ALTER TABLE car_statuses ADD COLUMN IF NOT EXISTS insurance_status INT;
ALTER TABLE car_statuses ADD COLUMN IF NOT EXISTS inspection_status INT;
ALTER TABLE car_statuses ADD COLUMN IF NOT EXISTS vignette_status INT;
ALTER TABLE car_statuses ADD COLUMN IF NOT EXISTS obligations_status INT;

-- Add failure counters with default 0 and NOT NULL
ALTER TABLE car_statuses ADD COLUMN IF NOT EXISTS insurance_failure_count INT DEFAULT 0 NOT NULL;
ALTER TABLE car_statuses ADD COLUMN IF NOT EXISTS inspection_failure_count INT DEFAULT 0 NOT NULL;
ALTER TABLE car_statuses ADD COLUMN IF NOT EXISTS vignette_failure_count INT DEFAULT 0 NOT NULL;
ALTER TABLE car_statuses ADD COLUMN IF NOT EXISTS obligations_failure_count INT DEFAULT 0 NOT NULL;

-- Add last error message columns
ALTER TABLE car_statuses ADD COLUMN IF NOT EXISTS last_insurance_error VARCHAR(2000);
ALTER TABLE car_statuses ADD COLUMN IF NOT EXISTS last_inspection_error VARCHAR(2000);
ALTER TABLE car_statuses ADD COLUMN IF NOT EXISTS last_vignette_error VARCHAR(2000);
ALTER TABLE car_statuses ADD COLUMN IF NOT EXISTS last_obligations_error VARCHAR(2000);
