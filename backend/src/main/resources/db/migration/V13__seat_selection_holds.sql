CREATE TABLE IF NOT EXISTS seat_selection_holds (
    seat_id BIGINT PRIMARY KEY REFERENCES seats(id) ON DELETE CASCADE,
    concert_id BIGINT NOT NULL REFERENCES concerts(id) ON DELETE CASCADE,
    hold_token VARCHAR(64) NOT NULL,
    expires_at TIMESTAMP WITH TIME ZONE NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS idx_seat_selection_holds_token ON seat_selection_holds (hold_token);
CREATE INDEX IF NOT EXISTS idx_seat_selection_holds_expires ON seat_selection_holds (expires_at);
CREATE INDEX IF NOT EXISTS idx_seat_selection_holds_concert ON seat_selection_holds (concert_id);
