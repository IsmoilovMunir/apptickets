ALTER TABLE admin_users
    ADD COLUMN IF NOT EXISTS telegram_chat_id VARCHAR(64);

CREATE UNIQUE INDEX IF NOT EXISTS idx_admin_users_telegram_chat_id
    ON admin_users (telegram_chat_id)
    WHERE telegram_chat_id IS NOT NULL;
