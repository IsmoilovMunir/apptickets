package com.surnekev.ticketing.service;

import com.surnekev.ticketing.domain.Concert;
import com.surnekev.ticketing.domain.Organizer;
import com.surnekev.ticketing.domain.Reservation;
import com.surnekev.ticketing.dto.PayoutCardDto;
import com.surnekev.ticketing.util.TipsLinks;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PaymentAccessTest {

    @Test
    void paymentMethodsAreOffByDefault() {
        Organizer organizer = Organizer.builder()
                .payoutCardHolder("Иван Иванов")
                .payoutCardNumber("4111111111111111")
                .tipsLink("https://tips.tips/abc")
                .build();

        PayoutCardDto dto = OrganizerService.toPayoutCard(organizer);

        assertThat(dto.cardEnabled()).isFalse();
        assertThat(dto.tipsLinkEnabled()).isFalse();
        assertThat(dto.configured()).isFalse();
        assertThat(dto.number()).isNull();
        assertThat(dto.tipsLink()).isNull();
    }

    @Test
    void tipsLinkNeedsAccessAndKeepsSnapshot() {
        Organizer organizer = Organizer.builder().tipsLink("https://tips.tips/new").build();
        Concert concert = new Concert();
        concert.setOrganizer(organizer);
        Reservation reservation = Reservation.builder().concert(concert).tipsLink("https://tips.tips/old").build();

        assertThat(PaymentService.tipsLinkOf(reservation)).isNull();
        organizer.setTipsLinkEnabled(true);
        assertThat(PaymentService.tipsLinkOf(reservation)).isEqualTo("https://tips.tips/old");
        reservation.setTipsLink(null);
        assertThat(PaymentService.tipsLinkOf(reservation)).isEqualTo("https://tips.tips/new");
    }

    @Test
    void receiptUploadNeedsCardOrTipsAccess() {
        Organizer organizer = Organizer.builder()
                .payoutCardHolder("Иван Иванов")
                .payoutCardNumber("4111111111111111")
                .tipsLink("https://tips.tips/abc")
                .build();
        Concert concert = new Concert();
        concert.setOrganizer(organizer);
        Reservation reservation = Reservation.builder()
                .concert(concert)
                .paymentStatus(com.surnekev.ticketing.domain.PaymentStatus.AWAITING)
                .build();

        assertThat(PaymentService.tipsLinkOf(reservation)).isNull();
        organizer.setPayoutCardEnabled(true);
        organizer.setTipsLinkEnabled(true);
        assertThat(PaymentService.tipsLinkOf(reservation)).isEqualTo("https://tips.tips/abc");
    }

    @Test
    void acceptsOnlyTipsLinks() {
        assertThat(TipsLinks.normalize("  ")).isNull();
        assertThat(TipsLinks.normalize("tips.tips/abc123")).isEqualTo("https://tips.tips/abc123");
        assertThat(TipsLinks.normalize("http://Pay.Tips.Tips/ru/abc?x=1")).isEqualTo("https://pay.tips.tips/ru/abc?x=1");
        assertThatThrownBy(() -> TipsLinks.normalize("https://tips.tips/ru")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> TipsLinks.normalize("https://tips.tips.example.com/abc")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> TipsLinks.normalize("https://example.com/abc")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> TipsLinks.normalize("javascript:alert(1)")).isInstanceOf(IllegalArgumentException.class);
    }
}
