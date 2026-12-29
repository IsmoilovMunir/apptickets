CREATE TABLE venues (
    id           BIGSERIAL PRIMARY KEY,
    name         VARCHAR(255) NOT NULL,
    city         VARCHAR(255),
    address      VARCHAR(500),
    lat          DOUBLE PRECISION,
    lon          DOUBLE PRECISION,
    description  TEXT,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at   TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE UNIQUE INDEX venues_name_unique ON venues (LOWER(name));

ALTER TABLE concerts
    ADD COLUMN IF NOT EXISTS venue_id BIGINT REFERENCES venues(id);

ALTER TABLE hall_schemes
    ADD COLUMN IF NOT EXISTS venue_id BIGINT REFERENCES venues(id);

CREATE INDEX IF NOT EXISTS idx_concerts_venue ON concerts(venue_id);
CREATE INDEX IF NOT EXISTS idx_hall_schemes_venue ON hall_schemes(venue_id);

-- Площадки из мероприятий: поле city у мероприятия хранит адрес для карты.
INSERT INTO venues (name, address, lat, lon)
SELECT DISTINCT ON (LOWER(BTRIM(c.venue)))
    BTRIM(c.venue),
    NULLIF(BTRIM(c.city), ''),
    c.venue_lat,
    c.venue_lon
FROM concerts c
WHERE c.venue IS NOT NULL AND BTRIM(c.venue) <> ''
ORDER BY LOWER(BTRIM(c.venue)), (c.venue_lat IS NOT NULL) DESC, c.id;

INSERT INTO venues (name, city)
SELECT DISTINCT ON (LOWER(BTRIM(s.venue)))
    BTRIM(s.venue),
    NULLIF(BTRIM(s.city), '')
FROM hall_schemes s
WHERE s.venue IS NOT NULL AND BTRIM(s.venue) <> ''
  AND NOT EXISTS (
      SELECT 1 FROM venues v WHERE LOWER(v.name) = LOWER(BTRIM(s.venue))
  )
ORDER BY LOWER(BTRIM(s.venue)), s.id;

UPDATE venues v
SET city = s.city
FROM hall_schemes s
WHERE s.venue IS NOT NULL
  AND LOWER(BTRIM(s.venue)) = LOWER(v.name)
  AND NULLIF(BTRIM(s.city), '') IS NOT NULL
  AND (v.city IS NULL OR BTRIM(v.city) = '');

UPDATE concerts c
SET venue_id = v.id
FROM venues v
WHERE c.venue IS NOT NULL
  AND BTRIM(c.venue) <> ''
  AND LOWER(BTRIM(c.venue)) = LOWER(v.name);

UPDATE hall_schemes s
SET venue_id = v.id
FROM venues v
WHERE s.venue IS NOT NULL
  AND BTRIM(s.venue) <> ''
  AND LOWER(BTRIM(s.venue)) = LOWER(v.name);
