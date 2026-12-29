CREATE TABLE IF NOT EXISTS concert_price_colors (
    id          BIGSERIAL PRIMARY KEY,
    concert_id  BIGINT NOT NULL REFERENCES concerts(id) ON DELETE CASCADE,
    price_cents INTEGER NOT NULL,
    color_hex   VARCHAR(7) NOT NULL,
    UNIQUE (concert_id, price_cents)
);
