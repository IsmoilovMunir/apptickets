ALTER TABLE reservations
    ADD COLUMN IF NOT EXISTS payment_receipt_path VARCHAR(255),
    ADD COLUMN IF NOT EXISTS payment_receipt_content_type VARCHAR(64),
    ADD COLUMN IF NOT EXISTS payment_receipt_uploaded_at TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS payment_receipt_status VARCHAR(32);
