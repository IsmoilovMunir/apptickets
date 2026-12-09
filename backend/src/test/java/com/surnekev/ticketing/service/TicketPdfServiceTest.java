package com.surnekev.ticketing.service;

import com.surnekev.ticketing.domain.Concert;
import com.surnekev.ticketing.domain.Reservation;
import com.surnekev.ticketing.domain.Seat;
import com.surnekev.ticketing.domain.SeatCategory;
import com.surnekev.ticketing.domain.Ticket;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class TicketPdfServiceTest {

    @Test
    void rendersTicketPdfForValidData() throws IOException {
        TicketPdfService service = new TicketPdfService();

        SeatCategory category = SeatCategory.builder()
                .name("VIP")
                .priceCents(1_000_000)
                .colorHex("#FFFFFF")
                .build();

        Seat seat = Seat.builder()
                .tableNumber(12)
                .chairNumber(9)
                .category(category)
                .build();

        Concert concert = Concert.builder()
                .title("Новогодний вечер с SAFARMUHAMMAD")
                .venue("м. Текстильщики, улица Юных Ленинцев, 12, ресторан «АСАКИ»")
                .concertDate(Instant.parse("2026-01-03T16:00:00Z"))
                .build();

        Reservation reservation = Reservation.builder()
                .buyerName("ИСМОИЛОВ МУНИР")
                .concert(concert)
                .build();

        Ticket ticket = Ticket.builder()
                .id(UUID.randomUUID())
                .reservation(reservation)
                .seat(seat)
                .ticketToken("test-token")
                .build();

        QrCodeService qrCodeService = new QrCodeService();
        byte[] qr = qrCodeService.generatePng(ticket.getTicketToken());
        byte[] pdf = service.renderTicket(ticket, qr);

        assertThat(pdf).isNotEmpty();
        try (PDDocument document = PDDocument.load(pdf)) {
            assertThat(document.getNumberOfPages()).isEqualTo(2);
            for (int i = 0; i < document.getNumberOfPages(); i++) {
                PDRectangle box = document.getPage(i).getMediaBox();
                assertThat(box.getWidth()).isCloseTo(TicketPdfService.PAGE_WIDTH_PT, within(1.5f));
                assertThat(box.getHeight()).isCloseTo(TicketPdfService.PAGE_HEIGHT_PT, within(1.5f));
            }
        }
    }
}

