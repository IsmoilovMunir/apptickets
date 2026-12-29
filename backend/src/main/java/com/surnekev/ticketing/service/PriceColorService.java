package com.surnekev.ticketing.service;

import com.surnekev.ticketing.domain.Concert;
import com.surnekev.ticketing.dto.PriceColorDto;
import com.surnekev.ticketing.repository.ConcertPriceColorRepository;
import com.surnekev.ticketing.repository.ConcertRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class PriceColorService {

    private static final Pattern HEX = Pattern.compile("^#[0-9A-Fa-f]{6}$");

    private final ConcertRepository concertRepository;
    private final ConcertPriceColorRepository priceColorRepository;
    private final ConcertAccess concertAccess;

    @Transactional(readOnly = true)
    public List<PriceColorDto> listPublic(Long concertId) {
        Concert concert = concertRepository.findById(concertId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Concert not found"));
        if (!concert.isPublished()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Concert not found");
        }
        return list(concertId);
    }

    @Transactional(readOnly = true)
    public List<PriceColorDto> listAdmin(Long concertId) {
        concertAccess.assertCanManage(concertId);
        return list(concertId);
    }

    @Transactional
    public List<PriceColorDto> save(Long concertId, List<PriceColorDto> colors) {
        concertAccess.assertCanManage(concertId);
        if (!concertRepository.existsById(concertId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Concert not found");
        }
        Map<Integer, String> unique = new LinkedHashMap<>();
        if (colors != null) {
            for (PriceColorDto color : colors) {
                if (color == null || color.priceCents() < 0) {
                    throw new IllegalArgumentException("Укажите цену для цвета");
                }
                String hex = color.colorHex() == null ? "" : color.colorHex().trim();
                if (!HEX.matcher(hex).matches()) {
                    throw new IllegalArgumentException("Цвет должен быть в формате #RRGGBB");
                }
                unique.put(color.priceCents(), hex.toUpperCase(Locale.ROOT));
            }
        }
        if (unique.isEmpty()) {
            priceColorRepository.deleteByConcertId(concertId);
            return List.of();
        }
        unique.forEach((price, hex) -> priceColorRepository.upsert(concertId, price, hex));
        priceColorRepository.deleteMissing(concertId, unique.keySet());
        return list(concertId);
    }

    private List<PriceColorDto> list(Long concertId) {
        return priceColorRepository.findByConcertIdOrderByPriceCentsDesc(concertId).stream()
                .map(item -> new PriceColorDto(item.getPriceCents(), item.getColorHex()))
                .toList();
    }
}
