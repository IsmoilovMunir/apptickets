ALTER TABLE reservations
    ADD COLUMN IF NOT EXISTS payment_status VARCHAR(32) NOT NULL DEFAULT 'AWAITING',
    ADD COLUMN IF NOT EXISTS payment_method VARCHAR(32),
    ADD COLUMN IF NOT EXISTS payment_amount_cents INTEGER,
    ADD COLUMN IF NOT EXISTS paid_at TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS payment_reference VARCHAR(128);

ALTER TABLE reservations
    DROP CONSTRAINT IF EXISTS reservations_payment_status_check;

ALTER TABLE reservations
    ADD CONSTRAINT reservations_payment_status_check
    CHECK (payment_status IN ('AWAITING', 'PAID', 'REFUNDED', 'CANCELLED'));

ALTER TABLE organizers
    ADD COLUMN IF NOT EXISTS fee_percent NUMERIC(5, 2) NOT NULL DEFAULT 0;

CREATE TABLE IF NOT EXISTS organizer_payouts (
    id              BIGSERIAL PRIMARY KEY,
    organizer_id    BIGINT NOT NULL REFERENCES organizers(id),
    period_from     DATE NOT NULL,
    period_to       DATE NOT NULL,
    gross_cents     INTEGER NOT NULL,
    refund_cents    INTEGER NOT NULL,
    fee_cents       INTEGER NOT NULL,
    amount_cents    INTEGER NOT NULL,
    status          VARCHAR(32) NOT NULL DEFAULT 'DRAFT',
    note            VARCHAR(500),
    paid_at         TIMESTAMPTZ,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT organizer_payouts_status_check CHECK (status IN ('DRAFT', 'PAID'))
);

CREATE INDEX IF NOT EXISTS idx_organizer_payouts_organizer ON organizer_payouts(organizer_id);

UPDATE reservations
SET payment_status = 'PAID',
    payment_method = COALESCE(payment_method, 'MANUAL'),
    paid_at = COALESCE(paid_at, created_at)
WHERE status IN ('CONFIRMED', 'PARTIALLY_CONFIRMED')
  AND payment_status = 'AWAITING';

UPDATE reservations
SET payment_status = 'CANCELLED'
WHERE status IN ('CANCELLED', 'EXPIRED')
  AND payment_status = 'AWAITING';
