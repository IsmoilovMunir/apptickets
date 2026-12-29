package com.surnekev.ticketing.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

@Entity
@Table(name = "seat_selection_holds")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SeatSelectionHold {

    @Id
    @Column(name = "seat_id")
    private Long seatId;

    @Column(name = "concert_id", nullable = false)
    private Long concertId;

    @Column(name = "session_id")
    private Long sessionId;

    @Column(name = "hold_token", nullable = false, length = 64)
    private String holdToken;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;
}
