CREATE TABLE IF NOT EXISTS scheme_requests (
    id             BIGSERIAL PRIMARY KEY,
    organizer_id   BIGINT REFERENCES organizers(id),
    concert_id     BIGINT REFERENCES concerts(id) ON DELETE SET NULL,
    title          VARCHAR(255) NOT NULL,
    comment        TEXT,
    contact_email  VARCHAR(255),
    status         VARCHAR(32) NOT NULL DEFAULT 'NEW',
    admin_comment  TEXT,
    scheme_id      BIGINT REFERENCES hall_schemes(id) ON DELETE SET NULL,
    created_by     VARCHAR(128),
    created_at     TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at     TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT scheme_requests_status_check CHECK (status IN ('NEW', 'IN_PROGRESS', 'DONE', 'REJECTED'))
);

CREATE INDEX IF NOT EXISTS idx_scheme_requests_status ON scheme_requests(status);
CREATE INDEX IF NOT EXISTS idx_scheme_requests_organizer ON scheme_requests(organizer_id);

CREATE TABLE IF NOT EXISTS scheme_request_files (
    id             BIGSERIAL PRIMARY KEY,
    request_id     BIGINT NOT NULL REFERENCES scheme_requests(id) ON DELETE CASCADE,
    file_path      TEXT NOT NULL,
    original_name  VARCHAR(255) NOT NULL,
    content_type   VARCHAR(128) NOT NULL,
    size_bytes     BIGINT NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_scheme_request_files_request ON scheme_request_files(request_id);
