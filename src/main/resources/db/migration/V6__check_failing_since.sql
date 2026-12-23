-- V6: when the current streak of failed checks began, per check (the page shows "problem for N days").
-- Rows that are failing right now: polling is daily, so a streak of N failures began about N-1 days before the last check.
ALTER TABLE car_statuses ADD COLUMN IF NOT EXISTS insurance_failing_since   TIMESTAMP;
ALTER TABLE car_statuses ADD COLUMN IF NOT EXISTS inspection_failing_since  TIMESTAMP;
ALTER TABLE car_statuses ADD COLUMN IF NOT EXISTS vignette_failing_since    TIMESTAMP;
ALTER TABLE car_statuses ADD COLUMN IF NOT EXISTS obligations_failing_since TIMESTAMP;

UPDATE car_statuses SET insurance_failing_since = DATEADD('DAY', -(insurance_failure_count - 1), last_checked) WHERE insurance_failure_count   > 0 AND insurance_failing_since   IS NULL;
UPDATE car_statuses SET inspection_failing_since = DATEADD('DAY', -(inspection_failure_count - 1), last_checked) WHERE inspection_failure_count  > 0 AND inspection_failing_since  IS NULL;
UPDATE car_statuses SET vignette_failing_since = DATEADD('DAY', -(vignette_failure_count - 1), last_checked) WHERE vignette_failure_count    > 0 AND vignette_failing_since    IS NULL;
UPDATE car_statuses SET obligations_failing_since = DATEADD('DAY', -(obligations_failure_count - 1), last_checked) WHERE obligations_failure_count > 0 AND obligations_failing_since IS NULL;
