-- V3: Consolidated migration for car_statuses
-- Covers: correct table name fix (V2 targeted "car_status" singular), status/failure/error
--         columns, legacy boolean cleanup, constraints, and notification-sent flags.
-- Safe to run on any environment: all statements are idempotent (IF NOT EXISTS / IF EXISTS).
-- DB: H2 2.x

-- 1) Create the table if it doesn't exist yet (fresh installs that skipped V1/V2 baseline)
CREATE TABLE IF NOT EXISTS car_statuses (
    id                      BIGINT AUTO_INCREMENT PRIMARY KEY,
    car_id                  BIGINT NOT NULL,
    insurance_expiry_date   DATE,
    inspection_expiry_date  DATE,
    vignette_expiry_date    DATE,
    insurance_company       VARCHAR(255),
    obligations_description VARCHAR(2000),
    last_checked            TIMESTAMP
);

-- 2) Status columns (enum ordinal: VALID=0, INVALID=1, ERROR=2; NULL = UNKNOWN)
ALTER TABLE car_statuses ADD COLUMN IF NOT EXISTS insurance_status    INT;
ALTER TABLE car_statuses ADD COLUMN IF NOT EXISTS inspection_status   INT;
ALTER TABLE car_statuses ADD COLUMN IF NOT EXISTS vignette_status     INT;
ALTER TABLE car_statuses ADD COLUMN IF NOT EXISTS obligations_status  INT;

-- 3) Failure counters
ALTER TABLE car_statuses ADD COLUMN IF NOT EXISTS insurance_failure_count   INT DEFAULT 0 NOT NULL;
ALTER TABLE car_statuses ADD COLUMN IF NOT EXISTS inspection_failure_count  INT DEFAULT 0 NOT NULL;
ALTER TABLE car_statuses ADD COLUMN IF NOT EXISTS vignette_failure_count    INT DEFAULT 0 NOT NULL;
ALTER TABLE car_statuses ADD COLUMN IF NOT EXISTS obligations_failure_count INT DEFAULT 0 NOT NULL;

-- 4) Last error message columns
ALTER TABLE car_statuses ADD COLUMN IF NOT EXISTS last_insurance_error    VARCHAR(2000);
ALTER TABLE car_statuses ADD COLUMN IF NOT EXISTS last_inspection_error   VARCHAR(2000);
ALTER TABLE car_statuses ADD COLUMN IF NOT EXISTS last_vignette_error     VARCHAR(2000);
ALTER TABLE car_statuses ADD COLUMN IF NOT EXISTS last_obligations_error  VARCHAR(2000);

-- 5) Drop legacy boolean columns (if still present from a very old schema before V1)
ALTER TABLE car_statuses DROP COLUMN IF EXISTS insurance_valid;
ALTER TABLE car_statuses DROP COLUMN IF EXISTS inspection_valid;
ALTER TABLE car_statuses DROP COLUMN IF EXISTS vignette_valid;
ALTER TABLE car_statuses DROP COLUMN IF EXISTS has_obligations;

-- 7) Constraints (car_id is a 1:1 FK to cars)
ALTER TABLE car_statuses ADD CONSTRAINT IF NOT EXISTS fk_car_statuses_car
    FOREIGN KEY (car_id) REFERENCES cars(id);

CREATE UNIQUE INDEX IF NOT EXISTS ux_car_statuses_car_id ON car_statuses(car_id);

-- 8) Notification-sent flags (prevent re-sending on every polling cycle)
ALTER TABLE car_statuses ADD COLUMN IF NOT EXISTS insurance_notified_invalid    BOOLEAN DEFAULT FALSE;
ALTER TABLE car_statuses ADD COLUMN IF NOT EXISTS inspection_notified_invalid   BOOLEAN DEFAULT FALSE;
ALTER TABLE car_statuses ADD COLUMN IF NOT EXISTS vignette_notified_invalid     BOOLEAN DEFAULT FALSE;
ALTER TABLE car_statuses ADD COLUMN IF NOT EXISTS obligations_notified_invalid  BOOLEAN DEFAULT FALSE;
