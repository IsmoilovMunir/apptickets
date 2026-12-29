package com.surnekev.ticketing.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.surnekev.ticketing.domain.PromoCode;
import com.surnekev.ticketing.domain.Seat;
import com.surnekev.ticketing.domain.SeatCategory;
import com.surnekev.ticketing.dto.CategoryQuantityRequest;
import com.surnekev.ticketing.dto.PromoCodeDto;
import com.surnekev.ticketing.dto.PromoCodeRequest;
import com.surnekev.ticketing.dto.PromoPreviewDto;
import com.surnekev.ticketing.dto.PromoPreviewRequest;
import com.surnekev.ticketing.repository.PromoCodeRepository;
import com.surnekev.ticketing.repository.SeatCategoryRepository;
import com.surnekev.ticketing.repository.SeatRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class PromoCodeService {

    private final PromoCodeRepository promoCodeRepository;
    private final SeatRepository seatRepository;
    private final SeatCategoryRepository seatCategoryRepository;
    private final com.surnekev.ticketing.repository.ReservationRepository reservationRepository;
    private final ObjectMapper objectMapper;

    @Transactional(readOnly = true)
    public List<PromoCodeDto> list() {
        return promoCodeRepository.findAllByOrderByCreatedAtDesc().stream().map(this::toDto).toList();
    }

    @Transactional
    public PromoCodeDto create(PromoCodeRequest request) {
        String code = normalize(request.code());
        if (!StringUtils.hasText(code)) {
            throw new IllegalArgumentException("Укажите код");
        }
        if (request.discountPercent() == null) {
            throw new IllegalArgumentException("Укажите скидку");
        }
        if (promoCodeRepository.findByCodeIgnoreCase(code).isPresent()) {
            throw new IllegalArgumentException("Такой промокод уже есть");
        }
        Instant now = Instant.now();
        PromoCode saved = promoCodeRepository.save(PromoCode.builder()
                .code(code)
                .discountPercent(request.discountPercent())
                .applicableCategoryIds(writeIds(request.applicableCategoryIds()))
                .active(request.active() == null || request.active())
                .validFrom(request.validFrom())
                .validTo(request.validTo())
                .usageLimit(request.usageLimit())
                .usedCount(0)
                .createdAt(now)
                .updatedAt(now)
                .build());
        return toDto(saved);
    }

    @Transactional
    public PromoCodeDto update(Long id, PromoCodeRequest request) {
        PromoCode promo = promoCodeRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Промокод не найден"));
        if (StringUtils.hasText(request.code())) {
            String code = normalize(request.code());
            promoCodeRepository.findByCodeIgnoreCase(code)
                    .filter(other -> !other.getId().equals(id))
                    .ifPresent(other -> {
                        throw new IllegalArgumentException("Такой промокод уже есть");
                    });
            promo.setCode(code);
        }
        if (request.discountPercent() != null) {
            promo.setDiscountPercent(request.discountPercent());
        }
        if (request.applicableCategoryIds() != null) {
            promo.setApplicableCategoryIds(writeIds(request.applicableCategoryIds()));
        }
        if (request.active() != null) {
            promo.setActive(request.active());
        }
        promo.setValidFrom(request.validFrom());
        promo.setValidTo(request.validTo());
        promo.setUsageLimit(request.usageLimit());
        promo.setUpdatedAt(Instant.now());
        return toDto(promoCodeRepository.save(promo));
    }

    @Transactional
    public void delete(Long id) {
        if (!promoCodeRepository.existsById(id)) {
            throw new IllegalArgumentException("Промокод не найден");
        }
        if (reservationRepository.countByPromoCodeId(id) > 0) {
            throw new IllegalArgumentException("Промокод уже использован в заказе, его можно только выключить");
        }
        promoCodeRepository.deleteById(id);
    }

    @Transactional(readOnly = true)
    public PromoPreviewDto preview(PromoPreviewRequest request) {
        PromoCode promo = requireUsable(request.code());
        List<Seat> seats = request.seatIds() == null || request.seatIds().isEmpty()
                ? List.of()
                : List.copyOf(seatRepository.findByIdIn(Set.copyOf(request.seatIds())));
        int original;
        int discounted;
        if (!seats.isEmpty()) {
            if (request.concertId() != null && seats.stream().anyMatch(seat ->
                    seat.getConcert() == null || !request.concertId().equals(seat.getConcert().getId()))) {
                throw new IllegalArgumentException("Место не относится к этому мероприятию");
            }
            original = seats.stream().mapToInt(this::price).sum();
            discounted = discountedAmount(promo, seats, original);
        } else {
            int[] amounts = categoryAmounts(promo, request.categoryQuantities());
            original = amounts[0];
            discounted = amounts[1];
        }
        return new PromoPreviewDto(
                promo.getCode(),
                promo.getDiscountPercent(),
                original,
                discounted,
                "Скидка " + promo.getDiscountPercent() + "%"
        );
    }

    private int[] categoryAmounts(PromoCode promo, List<CategoryQuantityRequest> quantities) {
        if (quantities == null || quantities.isEmpty()) {
            return new int[]{0, 0};
        }
        List<Long> allowed = readIds(promo.getApplicableCategoryIds());
        int original = 0;
        int discountBase = 0;
        for (CategoryQuantityRequest quantity : quantities) {
            if (quantity == null || quantity.categoryId() == null || quantity.quantity() <= 0) {
                continue;
            }
            SeatCategory category = seatCategoryRepository.findById(quantity.categoryId())
                    .orElseThrow(() -> new IllegalArgumentException("Категория не найдена"));
            int line = category.getPriceCents() * quantity.quantity();
            original += line;
            if (allowed.isEmpty() || allowed.contains(category.getId())) {
                discountBase += line;
            }
        }
        int discount = Math.round(discountBase * promo.getDiscountPercent() / 100f);
        return new int[]{original, Math.max(0, original - discount)};
    }

    @Transactional
    public PromoCode consume(String code) {
        if (!StringUtils.hasText(code)) {
            return null;
        }
        PromoCode promo = requireUsable(code);
        promo.setUsedCount(promo.getUsedCount() + 1);
        promo.setUpdatedAt(Instant.now());
        return promoCodeRepository.save(promo);
    }

    public int discountedAmount(PromoCode promo, List<Seat> seats, int original) {
        if (promo == null) {
            return original;
        }
        List<Long> allowed = readIds(promo.getApplicableCategoryIds());
        int discountBase = seats.stream()
                .filter(seat -> allowed.isEmpty() || (seat.getCategory() != null && allowed.contains(seat.getCategory().getId())))
                .mapToInt(this::price)
                .sum();
        int discount = Math.round(discountBase * promo.getDiscountPercent() / 100f);
        return Math.max(0, original - discount);
    }

    public PromoCode requireUsable(String code) {
        PromoCode promo = promoCodeRepository.findByCodeIgnoreCase(normalize(code))
                .orElseThrow(() -> new IllegalArgumentException("Промокод не найден"));
        Instant now = Instant.now();
        if (!promo.isActive()) {
            throw new IllegalArgumentException("Промокод выключен");
        }
        if (promo.getValidFrom() != null && now.isBefore(promo.getValidFrom())) {
            throw new IllegalArgumentException("Промокод ещё не действует");
        }
        if (promo.getValidTo() != null && now.isAfter(promo.getValidTo())) {
            throw new IllegalArgumentException("Срок промокода истёк");
        }
        if (promo.getUsageLimit() != null && promo.getUsedCount() >= promo.getUsageLimit()) {
            throw new IllegalArgumentException("Промокод уже использован нужное число раз");
        }
        return promo;
    }

    private PromoCodeDto toDto(PromoCode promo) {
        return new PromoCodeDto(
                promo.getId(),
                promo.getCode(),
                promo.getDiscountPercent(),
                readIds(promo.getApplicableCategoryIds()),
                promo.isActive(),
                promo.getValidFrom(),
                promo.getValidTo(),
                promo.getUsageLimit(),
                promo.getUsedCount(),
                promo.getCreatedAt(),
                promo.getUpdatedAt()
        );
    }

    private String normalize(String code) {
        return code == null ? "" : code.trim().toUpperCase(Locale.ROOT);
    }

    private int price(Seat seat) {
        if (seat.getPriceOverrideCents() != null) {
            return seat.getPriceOverrideCents();
        }
        return seat.getCategory() == null ? 0 : seat.getCategory().getPriceCents();
    }

    private String writeIds(List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(ids);
        } catch (JsonProcessingException ex) {
            throw new IllegalArgumentException("Не удалось сохранить категории промокода");
        }
    }

    private List<Long> readIds(String raw) {
        if (!StringUtils.hasText(raw)) {
            return List.of();
        }
        try {
            return objectMapper.readValue(raw, new TypeReference<>() {
            });
        } catch (JsonProcessingException ex) {
            return List.of();
        }
    }
}
