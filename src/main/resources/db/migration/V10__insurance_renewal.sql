-- V10: the policy that takes over, without a gap, from the insurance that is about to expire.
ALTER TABLE car_statuses ADD COLUMN IF NOT EXISTS insurance_renewal_expiry_date TIMESTAMP;
ALTER TABLE car_statuses ADD COLUMN IF NOT EXISTS insurance_renewal_company VARCHAR(255);
ALTER TABLE car_statuses ADD COLUMN IF NOT EXISTS insurance_renewal_notified BOOLEAN DEFAULT FALSE NOT NULL;
