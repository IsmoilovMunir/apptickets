-- Отметка о переносе прежних схем в библиотеку.
-- Перенос выполняется один раз, чтобы удалённые администратором схемы не появлялись снова.
CREATE TABLE IF NOT EXISTS scheme_library_seed (
    seed_key     VARCHAR(64) PRIMARY KEY,
    completed_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    imported     INTEGER NOT NULL DEFAULT 0
);
