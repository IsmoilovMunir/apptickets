CREATE TABLE IF NOT EXISTS concert_sessions (
    id                BIGSERIAL PRIMARY KEY,
    concert_id        BIGINT NOT NULL REFERENCES concerts(id) ON DELETE CASCADE,
    starts_at         TIMESTAMPTZ NOT NULL,
    event_start_time  TIMESTAMPTZ,
    guest_start_time  TIMESTAMPTZ,
    published         BOOLEAN NOT NULL DEFAULT TRUE,
    sales_open        BOOLEAN NOT NULL DEFAULT TRUE,
    created_at        TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_concert_sessions_concert ON concert_sessions(concert_id);

INSERT INTO concert_sessions (concert_id, starts_at, event_start_time, guest_start_time, published, sales_open, created_at)
SELECT c.id,
       COALESCE(c.concert_date, NOW()),
       c.event_start_time,
       c.guest_start_time,
       COALESCE(c.published, TRUE),
       TRUE,
       COALESCE(c.created_at, NOW())
FROM concerts c
WHERE NOT EXISTS (
    SELECT 1 FROM concert_sessions s WHERE s.concert_id = c.id
);

ALTER TABLE seats ADD COLUMN IF NOT EXISTS session_id BIGINT;

UPDATE seats s
SET session_id = cs.id
FROM concert_sessions cs
WHERE cs.concert_id = s.concert_id
  AND s.session_id IS NULL;

ALTER TABLE reservations ADD COLUMN IF NOT EXISTS session_id BIGINT;

UPDATE reservations r
SET session_id = cs.id
FROM concert_sessions cs
WHERE cs.concert_id = r.concert_id
  AND r.session_id IS NULL;

ALTER TABLE seat_selection_holds ADD COLUMN IF NOT EXISTS session_id BIGINT;

UPDATE seat_selection_holds h
SET session_id = cs.id
FROM concert_sessions cs
WHERE cs.concert_id = h.concert_id
  AND h.session_id IS NULL;

DO $$
DECLARE r RECORD;
BEGIN
  FOR r IN
    SELECT c.conname
    FROM pg_constraint c
    JOIN pg_class t ON t.oid = c.conrelid
    WHERE t.relname = 'seats' AND c.contype = 'u'
  LOOP
    EXECUTE format('ALTER TABLE seats DROP CONSTRAINT %I', r.conname);
  END LOOP;
END $$;

DROP INDEX IF EXISTS seats_concert_id_table_number_chair_number_key;
DROP INDEX IF EXISTS uk_seats_concert_table_chair;

CREATE UNIQUE INDEX IF NOT EXISTS seats_session_table_chair_uidx
    ON seats (session_id, table_number, chair_number);

CREATE INDEX IF NOT EXISTS idx_seats_session ON seats (session_id);
CREATE INDEX IF NOT EXISTS idx_reservations_session ON reservations (session_id);
CREATE INDEX IF NOT EXISTS idx_selection_holds_session ON seat_selection_holds (session_id);

DO $$
BEGIN
  IF NOT EXISTS (
    SELECT 1 FROM pg_constraint WHERE conname = 'seats_session_id_fkey'
  ) THEN
    ALTER TABLE seats
      ADD CONSTRAINT seats_session_id_fkey
      FOREIGN KEY (session_id) REFERENCES concert_sessions(id) ON DELETE CASCADE;
  END IF;
  IF NOT EXISTS (
    SELECT 1 FROM pg_constraint WHERE conname = 'reservations_session_id_fkey'
  ) THEN
    ALTER TABLE reservations
      ADD CONSTRAINT reservations_session_id_fkey
      FOREIGN KEY (session_id) REFERENCES concert_sessions(id);
  END IF;
END $$;
