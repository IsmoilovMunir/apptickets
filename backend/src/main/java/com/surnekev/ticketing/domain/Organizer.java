package com.surnekev.ticketing.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "organizers")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Organizer {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String name;

    @Column(name = "contact_name")
    private String contactName;

    private String phone;

    private String email;

    @Builder.Default
    private boolean enabled = true;

    @Column(name = "created_at")
    private Instant createdAt;

    @Column(name = "fee_percent", nullable = false)
    @Builder.Default
    private BigDecimal feePercent = BigDecimal.ZERO;

    @Column(name = "payout_card_holder")
    private String payoutCardHolder;

    @Column(name = "payout_card_bank", length = 128)
    private String payoutCardBank;

    @Column(name = "payout_card_number", length = 19)
    private String payoutCardNumber;

    @Column(name = "payout_card_enabled", nullable = false)
    @Builder.Default
    private boolean payoutCardEnabled = false;

    @Column(name = "tips_link_enabled", nullable = false)
    @Builder.Default
    private boolean tipsLinkEnabled = false;

    @Column(name = "tips_link", length = 500)
    private String tipsLink;
}
