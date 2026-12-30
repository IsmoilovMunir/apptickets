package com.surnekev.ticketing.service;

import com.surnekev.ticketing.domain.PaymentStatus;
import com.surnekev.ticketing.domain.Reservation;
import com.surnekev.ticketing.domain.ReservationStatus;
import com.surnekev.ticketing.domain.Seat;
import com.surnekev.ticketing.dto.PaymentDto;
import com.surnekev.ticketing.repository.ReservationRepository;
import com.surnekev.ticketing.service.receipt.ReceiptCheckResult;
import com.surnekev.ticketing.service.receipt.ReceiptOcrService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class PaymentReceiptService {

    private final ReservationRepository reservationRepository;
    private final ConcertAccess concertAccess;
    private final PaymentReceiptStorage storage;
    private final PaymentService paymentService;
    private final SeatHoldService seatHoldService;
    private final TelegramService telegramService;
    private final ReceiptOcrService receiptOcrService;

    @Value("${seatmap.hold-ttl-seconds:86400}")
    private long holdTtlSeconds;

    @Transactional
    public PaymentDto uploadPublic(UUID reservationId, MultipartFile file) {
        Reservation reservation = find(reservationId);
        assertUploadAllowed(reservation);
        PaymentReceiptStorage.PreparedReceipt prepared;
        try {
            prepared = storage.prepare(file);
        } catch (IOException ex) {
            throw new IllegalArgumentException("Не удалось прочитать чек");
        }
        ReceiptCheckResult check = recognizePrepared(reservation, prepared);
        if (!check.accepted()) {
            throw new IllegalArgumentException(check.rejectMessage(paymentService.amountCents(reservation)));
        }
        String previous = reservation.getPaymentReceiptPath();
        PaymentReceiptStorage.StoredReceipt stored;
        try {
            stored = storage.store(reservationId, prepared);
        } catch (IOException ex) {
            throw new IllegalArgumentException("Не удалось сохранить чек");
        }
        reservation.setPaymentReceiptPath(stored.storedName());
        reservation.setPaymentReceiptContentType(stored.contentType());
        reservation.setPaymentReceiptUploadedAt(Instant.now());
        reservation.setPaymentReceiptStatus("SUBMITTED");
        reservation.setPaymentReceiptCheckStatus(check.status());
        reservation.setPaymentReceiptAmountCents(check.amountCents());
        reservation.setPaymentReceiptPaidAt(check.paidAt());
        reservation.setPaymentReceiptAmountMatches(check.amountMatches());
        reservation.setPaymentReceiptCheckNote(check.note());
        extendHold(reservation);
        reservationRepository.save(reservation);
        storage.deleteQuietly(previous);
        try {
            telegramService.notifyPaymentReceipt(reservation);
        } catch (Exception ex) {
            log.warn("Не удалось отправить уведомление о чеке заказа {}", reservationId, ex);
        }
        return paymentService.publicPayment(reservationId);
    }

    @Transactional(readOnly = true)
    public ReceiptFile adminFile(UUID reservationId) {
        concertAccess.assertCanManageReservationOrTicket(reservationId);
        Reservation reservation = find(reservationId);
        if (!receiptAccepted(reservation)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Чек ещё не загружен");
        }
        Path path = storage.resolve(reservation.getPaymentReceiptPath());
        String contentType = reservation.getPaymentReceiptContentType() == null
                ? "application/octet-stream"
                : reservation.getPaymentReceiptContentType();
        return new ReceiptFile(new FileSystemResource(path), contentType, reservation.getPaymentReceiptPath());
    }

    private ReceiptCheckResult recognizePrepared(Reservation reservation, PaymentReceiptStorage.PreparedReceipt prepared) {
        Path temp = null;
        try {
            temp = Files.createTempFile("receipt-check-", prepared.type().extension());
            Files.write(temp, prepared.bytes());
            return receiptOcrService.recognize(
                    temp,
                    prepared.type().contentType(),
                    paymentService.amountCents(reservation),
                    reservation.getCreatedAt(),
                    PaymentService.tipsLinkOf(reservation) != null
            );
        } catch (Exception ex) {
            log.warn("Не удалось проверить чек заказа {}", reservation.getId(), ex);
            return ReceiptCheckResult.unavailable();
        } finally {
            if (temp != null) {
                try {
                    Files.deleteIfExists(temp);
                } catch (IOException ignored) {
                    // Временный файл проверки можно оставить системе.
                }
            }
        }
    }

    public static boolean receiptAccepted(Reservation reservation) {
        return reservation != null
                && reservation.getPaymentReceiptPath() != null
                && ReceiptCheckResult.acceptedStored(
                        reservation.getPaymentReceiptCheckStatus(),
                        reservation.getPaymentReceiptAmountMatches()
                );
    }

    private void assertUploadAllowed(Reservation reservation) {
        if (reservation.getPaymentStatus() != PaymentStatus.AWAITING) {
            throw new IllegalArgumentException("Чек можно загрузить только для заказа, который ждёт оплату");
        }
        if (reservation.getStatus() == ReservationStatus.CANCELLED || reservation.getStatus() == ReservationStatus.EXPIRED) {
            throw new IllegalArgumentException("Этот заказ уже закрыт");
        }
        if (reservation.getExpiresAt() != null && reservation.getExpiresAt().isBefore(Instant.now())) {
            throw new IllegalArgumentException("Срок брони истёк");
        }
        if (!paymentService.receiptUploadAllowed(reservation)) {
            throw new IllegalArgumentException("Чек можно загрузить, когда доступна оплата на карту или через tips.tips");
        }
    }

    private void extendHold(Reservation reservation) {
        Instant extended = Instant.now().plusSeconds(holdTtlSeconds);
        if (reservation.getExpiresAt() == null || reservation.getExpiresAt().isBefore(extended)) {
            reservation.setExpiresAt(extended);
        }
        Set<Long> seatIds = reservation.getSeats() == null
                ? Set.of()
                : reservation.getSeats().stream().map(Seat::getId).collect(Collectors.toSet());
        if (!seatIds.isEmpty()) {
            try {
                seatHoldService.refresh(seatIds);
            } catch (Exception ex) {
                log.warn("Не удалось продлить бронь мест после загрузки чека", ex);
            }
        }
    }

    private Reservation find(UUID id) {
        return reservationRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Заказ не найден"));
    }

    public record ReceiptFile(Resource resource, String contentType, String filename) {
    }
}
