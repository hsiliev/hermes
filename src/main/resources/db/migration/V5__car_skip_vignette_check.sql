-- V5: Per-car option to skip the vignette check (e.g. vehicles that do not need a vignette).
-- DB: H2 2.x

ALTER TABLE cars ADD COLUMN IF NOT EXISTS skip_vignette_check BOOLEAN DEFAULT FALSE NOT NULL;
