CREATE TABLE IF NOT EXISTS promo_codes (
    id                       BIGSERIAL PRIMARY KEY,
    code                     VARCHAR(64) NOT NULL UNIQUE,
    discount_percent         INTEGER NOT NULL,
    applicable_category_ids  TEXT,
    active                   BOOLEAN NOT NULL DEFAULT TRUE,
    valid_from               TIMESTAMPTZ,
    valid_to                 TIMESTAMPTZ,
    usage_limit              INTEGER,
    used_count               INTEGER NOT NULL DEFAULT 0,
    created_at               TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at               TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT promo_codes_discount_check CHECK (discount_percent BETWEEN 1 AND 100)
);

ALTER TABLE reservations
    ADD COLUMN IF NOT EXISTS promo_code_id BIGINT REFERENCES promo_codes(id),
    ADD COLUMN IF NOT EXISTS discount_percent INTEGER;
