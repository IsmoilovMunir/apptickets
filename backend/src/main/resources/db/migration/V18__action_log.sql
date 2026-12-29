CREATE TABLE IF NOT EXISTS action_log (
    id             BIGSERIAL PRIMARY KEY,
    actor          VARCHAR(128) NOT NULL,
    action         VARCHAR(32) NOT NULL,
    concert_id     BIGINT REFERENCES concerts(id) ON DELETE SET NULL,
    concert_title  VARCHAR(255),
    target_type    VARCHAR(32),
    target_id      VARCHAR(64),
    details        TEXT,
    created_at     TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT action_log_action_check CHECK (action IN ('PRICE_CHANGE', 'ORDER_CONFIRM', 'REFUND'))
);

CREATE INDEX IF NOT EXISTS idx_action_log_created ON action_log(created_at DESC);
CREATE INDEX IF NOT EXISTS idx_action_log_concert ON action_log(concert_id);
CREATE INDEX IF NOT EXISTS idx_action_log_action ON action_log(action);
