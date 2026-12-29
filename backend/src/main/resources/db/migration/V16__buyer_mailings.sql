CREATE TABLE IF NOT EXISTS buyer_mailings (
    id               BIGSERIAL PRIMARY KEY,
    concert_id       BIGINT NOT NULL REFERENCES concerts(id),
    kind             VARCHAR(32) NOT NULL,
    audience         VARCHAR(32) NOT NULL,
    subject          VARCHAR(255) NOT NULL,
    body             TEXT NOT NULL,
    recipient_count  INTEGER NOT NULL DEFAULT 0,
    sent_count       INTEGER NOT NULL DEFAULT 0,
    failed_count     INTEGER NOT NULL DEFAULT 0,
    status           VARCHAR(32) NOT NULL DEFAULT 'SENT',
    created_by       VARCHAR(128),
    created_at       TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    sent_at          TIMESTAMPTZ,
    CONSTRAINT buyer_mailings_kind_check CHECK (kind IN ('DATE_CHANGE', 'CANCELLATION', 'REMINDER', 'CUSTOM')),
    CONSTRAINT buyer_mailings_audience_check CHECK (audience IN ('TICKET_HOLDERS', 'WITH_HOLDS')),
    CONSTRAINT buyer_mailings_status_check CHECK (status IN ('SENT', 'PARTIAL', 'FAILED'))
);

CREATE TABLE IF NOT EXISTS buyer_mailing_recipients (
    id               BIGSERIAL PRIMARY KEY,
    mailing_id       BIGINT NOT NULL REFERENCES buyer_mailings(id) ON DELETE CASCADE,
    reservation_id   UUID,
    buyer_name       VARCHAR(255),
    email            VARCHAR(255) NOT NULL,
    status           VARCHAR(32) NOT NULL,
    error            VARCHAR(500),
    CONSTRAINT buyer_mailing_recipients_status_check CHECK (status IN ('SENT', 'FAILED'))
);

CREATE INDEX IF NOT EXISTS idx_buyer_mailings_concert ON buyer_mailings(concert_id);
CREATE INDEX IF NOT EXISTS idx_buyer_mailing_recipients_mailing ON buyer_mailing_recipients(mailing_id);
