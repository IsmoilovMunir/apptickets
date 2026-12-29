ALTER TABLE organizers
    ADD COLUMN IF NOT EXISTS payout_card_holder VARCHAR(255),
    ADD COLUMN IF NOT EXISTS payout_card_bank VARCHAR(128),
    ADD COLUMN IF NOT EXISTS payout_card_number VARCHAR(19);

ALTER TABLE reservations
    ADD COLUMN IF NOT EXISTS payout_card_holder VARCHAR(255),
    ADD COLUMN IF NOT EXISTS payout_card_bank VARCHAR(128),
    ADD COLUMN IF NOT EXISTS payout_card_number VARCHAR(19);
