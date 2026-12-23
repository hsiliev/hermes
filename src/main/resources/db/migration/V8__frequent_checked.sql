-- V8: when the two-hourly clamp and towing check last ran (last_checked stays the daily poll).

ALTER TABLE car_statuses ADD COLUMN IF NOT EXISTS frequent_checked TIMESTAMP;
