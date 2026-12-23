-- V4: Store expiry as date + time (TIMESTAMP) instead of DATE only.
-- Existing date-only values are treated as valid until the end of that day (23:59:59).
-- DB: H2 2.x

ALTER TABLE car_statuses ALTER COLUMN insurance_expiry_date  SET DATA TYPE TIMESTAMP;
ALTER TABLE car_statuses ALTER COLUMN inspection_expiry_date SET DATA TYPE TIMESTAMP;
ALTER TABLE car_statuses ALTER COLUMN vignette_expiry_date   SET DATA TYPE TIMESTAMP;

UPDATE car_statuses SET insurance_expiry_date  = DATEADD(SECOND, 86399, insurance_expiry_date)  WHERE insurance_expiry_date  IS NOT NULL;
UPDATE car_statuses SET inspection_expiry_date = DATEADD(SECOND, 86399, inspection_expiry_date) WHERE inspection_expiry_date IS NOT NULL;
UPDATE car_statuses SET vignette_expiry_date   = DATEADD(SECOND, 86399, vignette_expiry_date)   WHERE vignette_expiry_date   IS NOT NULL;
