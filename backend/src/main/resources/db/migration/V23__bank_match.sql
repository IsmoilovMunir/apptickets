ALTER TABLE reservations
    ADD COLUMN IF NOT EXISTS bank_matched_at TIMESTAMPTZ;
