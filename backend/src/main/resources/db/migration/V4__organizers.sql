CREATE TABLE organizers (
    id            BIGSERIAL PRIMARY KEY,
    name          VARCHAR(255) NOT NULL,
    contact_name  VARCHAR(255),
    phone         VARCHAR(64),
    email         VARCHAR(255),
    enabled       BOOLEAN NOT NULL DEFAULT TRUE,
    created_at    TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

ALTER TABLE admin_users
    ADD COLUMN organizer_id BIGINT REFERENCES organizers(id);

ALTER TABLE concerts
    ADD COLUMN organizer_id BIGINT REFERENCES organizers(id);

CREATE INDEX idx_admin_users_organizer ON admin_users(organizer_id);
CREATE INDEX idx_concerts_organizer ON concerts(organizer_id);
