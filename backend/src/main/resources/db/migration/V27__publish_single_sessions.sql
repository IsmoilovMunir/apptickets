-- Мероприятия из мастера создавались черновиком, и их единственный сеанс оставался скрытым после публикации.
-- Видимостью мероприятия с одним сеансом управляет concerts.published.
UPDATE concert_sessions s
SET published = TRUE
WHERE s.published = FALSE
  AND NOT EXISTS (
    SELECT 1 FROM concert_sessions other
    WHERE other.concert_id = s.concert_id
      AND other.id <> s.id
  );
