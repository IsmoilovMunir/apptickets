CREATE TABLE hall_schemes (
    id           BIGSERIAL PRIMARY KEY,
    name         VARCHAR(255) NOT NULL,
    venue        VARCHAR(255),
    city         VARCHAR(255),
    description  TEXT,
    status       VARCHAR(32) NOT NULL DEFAULT 'DRAFT',
    source_json  TEXT,
    svg_content  TEXT,
    layout_json  TEXT,
    version      INTEGER NOT NULL DEFAULT 1,
    source_type  VARCHAR(32) NOT NULL DEFAULT 'IMPORT',
    created_by   VARCHAR(128),
    created_at   TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at   TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT hall_schemes_status_check CHECK (status IN ('DRAFT', 'PUBLISHED', 'ARCHIVED'))
);

CREATE INDEX idx_hall_schemes_status ON hall_schemes(status);

ALTER TABLE concerts
    ADD COLUMN IF NOT EXISTS scheme_id BIGINT REFERENCES hall_schemes(id);

ALTER TABLE concerts
    ADD COLUMN IF NOT EXISTS scheme_version INTEGER;

CREATE INDEX IF NOT EXISTS idx_concerts_scheme ON concerts(scheme_id);
