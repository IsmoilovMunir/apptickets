ALTER TABLE reservations
    ADD COLUMN IF NOT EXISTS payment_receipt_check_status VARCHAR(32),
    ADD COLUMN IF NOT EXISTS payment_receipt_amount_cents INTEGER,
    ADD COLUMN IF NOT EXISTS payment_receipt_paid_at TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS payment_receipt_amount_matches BOOLEAN,
    ADD COLUMN IF NOT EXISTS payment_receipt_check_note VARCHAR(500);
