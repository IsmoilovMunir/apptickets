-- Содержимое вложений хранится в базе, чтобы файлы не попадали
-- в публично раздаваемый каталог uploads и сохранялись при перезапуске.
ALTER TABLE scheme_request_files
    ADD COLUMN IF NOT EXISTS content BYTEA;
