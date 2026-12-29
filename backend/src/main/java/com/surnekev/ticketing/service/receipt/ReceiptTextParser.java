package com.surnekev.ticketing.service.receipt;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class ReceiptTextParser {

    private static final ZoneId MOSCOW = ZoneId.of("Europe/Moscow");
    private static final DateTimeFormatter NOTE_TIME = DateTimeFormatter.ofPattern("dd.MM.yyyy, HH:mm")
            .withZone(MOSCOW);
    private static final int MAX_AMOUNT_CENTS = 10_000_000_00;
    private static final int MIN_AMOUNT_CENTS = 100;

    private static final String[] RECEIPT_MARKERS = {
            "чек", "квитанц", "перевод", "оплат", "сбп", "банк", "операц", "зачисл",
            "получател", "отправител", "сбер", "тинькофф", "т-банк", "тбанк", "втб",
            "альфа", "успешно", "платеж", "платёж", "receipt", "transfer", "payment"
    };

    private static final Map<String, Integer> MONTHS = Map.ofEntries(
            Map.entry("января", 1),
            Map.entry("февраля", 2),
            Map.entry("марта", 3),
            Map.entry("апреля", 4),
            Map.entry("мая", 5),
            Map.entry("июня", 6),
            Map.entry("июля", 7),
            Map.entry("августа", 8),
            Map.entry("сентября", 9),
            Map.entry("октября", 10),
            Map.entry("ноября", 11),
            Map.entry("декабря", 12)
    );

    private static final Pattern LABELED_AMOUNT = Pattern.compile(
            "(?iu)(?:сумма(?:\\s+перевода|\\s+операции|\\s+платежа)?|итого|amount)[^\\d]{0,32}"
                    + "(\\d[\\d\\s\\u00A0]{0,16}(?:[.,]\\d{2})?)"
    );
    private static final Pattern CURRENCY_AMOUNT = Pattern.compile(
            "(?<!\\d)(\\d{1,3}(?:[\\s\\u00A0]\\d{3})+|\\d+)(?:[.,](\\d{2}))?\\s*(?:₽|руб(?:\\.|лей|ля|ль)?|rur|rub)"
    );
    private static final Pattern DECIMAL_AMOUNT = Pattern.compile(
            "(?<!\\d)(\\d{3,7})[.,](\\d{2})(?!\\d)"
    );
    private static final Pattern NUMERIC_DATE = Pattern.compile(
            "(?<!\\d)(\\d{1,2})[./-](\\d{1,2})[./-](\\d{4}|\\d{2})(?:[,\\s]+(\\d{1,2}):(\\d{2})(?::(\\d{2}))?)?"
    );
    private static final Pattern TEXT_DATE = Pattern.compile(
            "(?<!\\d)(\\d{1,2})\\s+(января|февраля|марта|апреля|мая|июня|июля|августа|сентября|октября|ноября|декабря)\\s+(\\d{4})"
                    + "(?:\\s*(?:г\\.?)?\\s*[, ]*(\\d{1,2}):(\\d{2})(?::(\\d{2}))?)?",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE
    );
    private static final Pattern LABELED_DATE = Pattern.compile(
            "(?iu)(?:дата(?:\\s+и\\s+время)?|время операции|date)[^\\d]{0,24}"
    );

    private ReceiptTextParser() {
    }

    private static final String[] TIPS_MARKERS = {"tips", "чаев", "донат"};
    private static final int TIPS_MAX_FEE_PERCENT = 10;

    public static ReceiptCheckResult parse(String rawText, Integer orderAmountCents, Instant orderCreatedAt) {
        return parse(rawText, orderAmountCents, orderCreatedAt, false);
    }

    public static ReceiptCheckResult parse(String rawText, Integer orderAmountCents, Instant orderCreatedAt, boolean tipsAllowed) {
        String text = normalize(rawText);
        if (text.length() < 12) {
            return ReceiptCheckResult.unreadable();
        }
        Integer amountCents = findAmount(text, orderAmountCents);
        Instant paidAt = findPaidAt(text, orderCreatedAt);
        boolean looksLikeReceipt = looksLikeReceipt(text, amountCents)
                || (tipsAllowed && amountCents != null && hasTipsMarker(text));
        if (!looksLikeReceipt) {
            return new ReceiptCheckResult(
                    ReceiptCheckResult.NOT_RECEIPT,
                    amountCents,
                    paidAt,
                    matchAmount(amountCents, orderAmountCents),
                    "Файл не похож на чек перевода. Добавьте новый чек."
            );
        }
        if (amountCents == null) {
            return new ReceiptCheckResult(
                    ReceiptCheckResult.PARTIAL,
                    null,
                    paidAt,
                    null,
                    partialNote(paidAt)
            );
        }
        Boolean amountMatches = matchAmount(amountCents, orderAmountCents);
        if (tipsAllowed && Boolean.FALSE.equals(amountMatches)) {
            Integer withFee = findAmountWithTipsFee(text, orderAmountCents);
            if (withFee != null) {
                StringBuilder note = new StringBuilder("Похоже на чек. Сумма ").append(money(withFee))
                        .append(" включает комиссию сервиса к заказу ").append(money(orderAmountCents)).append('.');
                if (paidAt != null) {
                    note.append(" Дата: ").append(NOTE_TIME.format(paidAt)).append('.');
                }
                return new ReceiptCheckResult(ReceiptCheckResult.RECOGNIZED, withFee, paidAt, true, trimNote(note.toString()));
            }
        }
        return new ReceiptCheckResult(
                ReceiptCheckResult.RECOGNIZED,
                amountCents,
                paidAt,
                amountMatches,
                recognizedNote(amountCents, amountMatches, orderAmountCents, paidAt, orderCreatedAt)
        );
    }

    static String normalize(String rawText) {
        if (rawText == null) {
            return "";
        }
        return rawText.replace('\u00A0', ' ')
                .replace('ё', 'е')
                .replace('Ё', 'Е')
                .replaceAll("\\s+", " ")
                .trim();
    }

    private static boolean looksLikeReceipt(String text, Integer amountCents) {
        String lower = text.toLowerCase(Locale.ROOT);
        int hits = 0;
        for (String marker : RECEIPT_MARKERS) {
            if (lower.contains(marker)) {
                hits++;
            }
        }
        return hits >= 2 || (hits >= 1 && amountCents != null);
    }

    private static boolean hasTipsMarker(String text) {
        String lower = text.toLowerCase(Locale.ROOT);
        for (String marker : TIPS_MARKERS) {
            if (lower.contains(marker)) {
                return true;
            }
        }
        return false;
    }

    private static Integer findAmountWithTipsFee(String text, int orderAmountCents) {
        long max = (long) orderAmountCents * (100 + TIPS_MAX_FEE_PERCENT) / 100;
        List<Integer> amounts = new ArrayList<>(collect(LABELED_AMOUNT, text, true));
        amounts.addAll(collect(CURRENCY_AMOUNT, text, false));
        amounts.addAll(collectDecimals(text));
        for (Integer amount : amounts) {
            if (amount > orderAmountCents && amount <= max) {
                return amount;
            }
        }
        return null;
    }

    private static Integer findAmount(String text, Integer orderAmountCents) {
        List<Integer> labeled = collect(LABELED_AMOUNT, text, true);
        List<Integer> currency = collect(CURRENCY_AMOUNT, text, false);
        List<Integer> decimals = collectDecimals(text);
        if (orderAmountCents != null && orderAmountCents > 0) {
            if (contains(labeled, orderAmountCents) || contains(currency, orderAmountCents) || contains(decimals, orderAmountCents)) {
                return orderAmountCents;
            }
            Integer orderHit = findExactOrderAmount(text, orderAmountCents);
            if (orderHit != null) {
                return orderHit;
            }
        }
        if (!labeled.isEmpty()) {
            return labeled.get(0);
        }
        if (!currency.isEmpty()) {
            return currency.get(0);
        }
        if (!decimals.isEmpty()) {
            return decimals.get(0);
        }
        return null;
    }

    private static List<Integer> collect(Pattern pattern, String text, boolean labeled) {
        List<Integer> amounts = new ArrayList<>();
        Matcher matcher = pattern.matcher(text);
        while (matcher.find()) {
            Integer cents = labeled
                    ? parseAmount(matcher.group(1), null)
                    : parseAmount(matcher.group(1), matcher.groupCount() >= 2 ? matcher.group(2) : null);
            if (cents != null && !amounts.contains(cents)) {
                amounts.add(cents);
            }
        }
        return amounts;
    }

    private static List<Integer> collectDecimals(String text) {
        List<Integer> amounts = new ArrayList<>();
        Matcher matcher = DECIMAL_AMOUNT.matcher(text);
        while (matcher.find()) {
            Integer cents = parseAmount(matcher.group(1), matcher.group(2));
            if (cents != null && !amounts.contains(cents)) {
                amounts.add(cents);
            }
        }
        return amounts;
    }

    private static Integer findExactOrderAmount(String text, int orderAmountCents) {
        if (orderAmountCents % 100 != 0) {
            return null;
        }
        int rubles = orderAmountCents / 100;
        String grouped = String.format(Locale.US, "%,d", rubles).replace(',', ' ');
        Pattern exact = Pattern.compile("(?<!\\d)" + Pattern.quote(String.valueOf(rubles)) + "(?!\\d)");
        if (exact.matcher(text).find()) {
            return orderAmountCents;
        }
        if (!grouped.equals(String.valueOf(rubles))) {
            Pattern groupedPattern = Pattern.compile("(?<!\\d)" + Pattern.quote(grouped) + "(?!\\d)");
            if (groupedPattern.matcher(text).find()) {
                return orderAmountCents;
            }
        }
        return null;
    }

    static Integer parseAmount(String whole, String fraction) {
        if (whole == null || whole.isBlank()) {
            return null;
        }
        String compact = whole.replace(" ", "").replace("\u00A0", "");
        String rubles = compact;
        String kopecks = fraction;
        int separator = Math.max(compact.lastIndexOf(','), compact.lastIndexOf('.'));
        if (separator >= 0 && compact.length() - separator == 3) {
            rubles = compact.substring(0, separator);
            kopecks = compact.substring(separator + 1);
        }
        if (!rubles.chars().allMatch(Character::isDigit) || rubles.isEmpty()) {
            return null;
        }
        if (kopecks != null && (kopecks.length() != 2 || !kopecks.chars().allMatch(Character::isDigit))) {
            return null;
        }
        try {
            long cents = Long.parseLong(rubles) * 100L + (kopecks == null ? 0 : Integer.parseInt(kopecks));
            if (cents < MIN_AMOUNT_CENTS || cents > MAX_AMOUNT_CENTS) {
                return null;
            }
            return (int) cents;
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private static Instant findPaidAt(String text, Instant orderCreatedAt) {
        List<Instant> labeled = new ArrayList<>();
        Matcher labeledPrefix = LABELED_DATE.matcher(text);
        while (labeledPrefix.find()) {
            Instant parsed = firstDate(text.substring(labeledPrefix.end(), Math.min(text.length(), labeledPrefix.end() + 40)));
            if (parsed != null) {
                labeled.add(parsed);
            }
        }
        if (!labeled.isEmpty()) {
            return pickDate(labeled, orderCreatedAt);
        }
        List<Instant> all = new ArrayList<>();
        collectDates(NUMERIC_DATE, text, all, false);
        collectDates(TEXT_DATE, text, all, true);
        return pickDate(all, orderCreatedAt);
    }

    private static Instant firstDate(String snippet) {
        List<Instant> found = new ArrayList<>();
        collectDates(NUMERIC_DATE, snippet, found, false);
        collectDates(TEXT_DATE, snippet, found, true);
        return found.isEmpty() ? null : found.get(0);
    }

    private static void collectDates(Pattern pattern, String text, List<Instant> target, boolean namedMonth) {
        Matcher matcher = pattern.matcher(text);
        while (matcher.find()) {
            Instant parsed = namedMonth ? parseNamedDate(matcher) : parseNumericDate(matcher);
            if (parsed != null && !target.contains(parsed)) {
                target.add(parsed);
            }
        }
    }

    private static Instant parseNumericDate(Matcher matcher) {
        int day = Integer.parseInt(matcher.group(1));
        int month = Integer.parseInt(matcher.group(2));
        int year = Integer.parseInt(matcher.group(3));
        if (year < 100) {
            year += 2000;
        }
        return toInstant(day, month, year, matcher.group(4), matcher.group(5), matcher.group(6));
    }

    private static Instant parseNamedDate(Matcher matcher) {
        int day = Integer.parseInt(matcher.group(1));
        Integer month = MONTHS.get(matcher.group(2).toLowerCase(Locale.ROOT));
        if (month == null) {
            return null;
        }
        int year = Integer.parseInt(matcher.group(3));
        return toInstant(day, month, year, matcher.group(4), matcher.group(5), matcher.group(6));
    }

    private static Instant toInstant(int day, int month, int year, String hour, String minute, String second) {
        try {
            LocalDate date = LocalDate.of(year, month, day);
            LocalTime time = hour == null
                    ? LocalTime.MIDNIGHT
                    : LocalTime.of(Integer.parseInt(hour), Integer.parseInt(minute), second == null ? 0 : Integer.parseInt(second));
            return LocalDateTime.of(date, time).atZone(MOSCOW).toInstant();
        } catch (Exception ex) {
            return null;
        }
    }

    private static Instant pickDate(List<Instant> dates, Instant orderCreatedAt) {
        if (dates.isEmpty()) {
            return null;
        }
        Instant now = Instant.now();
        Instant best = dates.get(0);
        long bestScore = Long.MAX_VALUE;
        Instant anchor = orderCreatedAt == null ? now : orderCreatedAt;
        for (Instant date : dates) {
            if (date.isAfter(now.plusSeconds(2 * 24 * 3600L))) {
                continue;
            }
            long score = Math.abs(date.getEpochSecond() - anchor.getEpochSecond());
            if (score < bestScore) {
                bestScore = score;
                best = date;
            }
        }
        return best;
    }

    private static Boolean matchAmount(Integer amountCents, Integer orderAmountCents) {
        if (amountCents == null || orderAmountCents == null || orderAmountCents <= 0) {
            return null;
        }
        return amountCents.equals(orderAmountCents);
    }

    private static String recognizedNote(
            int amountCents,
            Boolean amountMatches,
            Integer orderAmountCents,
            Instant paidAt,
            Instant orderCreatedAt
    ) {
        StringBuilder note = new StringBuilder("Похоже на чек. Сумма ").append(money(amountCents));
        if (Boolean.TRUE.equals(amountMatches)) {
            note.append(" совпадает с заказом.");
        } else if (Boolean.FALSE.equals(amountMatches) && orderAmountCents != null) {
            note.append(" не совпадает с заказом ").append(money(orderAmountCents)).append('.');
        } else {
            note.append('.');
        }
        if (paidAt != null) {
            note.append(" Дата: ").append(NOTE_TIME.format(paidAt)).append('.');
            if (orderCreatedAt != null && paidAt.isBefore(orderCreatedAt.minusSeconds(2 * 24 * 3600L))) {
                note.append(" Дата раньше создания заказа.");
            }
        }
        return trimNote(note.toString());
    }

    private static String partialNote(Instant paidAt) {
        StringBuilder note = new StringBuilder("Похоже на чек, но сумму прочитать не удалось. Добавьте новый чек.");
        if (paidAt != null) {
            note.append(" Дата: ").append(NOTE_TIME.format(paidAt)).append('.');
        }
        return trimNote(note.toString());
    }

    static String money(int cents) {
        int rubles = cents / 100;
        int kopecks = Math.abs(cents % 100);
        String grouped = String.format(Locale.forLanguageTag("ru-RU"), "%,d", rubles).replace('\u00A0', ' ').replace(',', ' ');
        if (kopecks == 0) {
            return grouped + " ₽";
        }
        return grouped + "," + String.format(Locale.ROOT, "%02d", kopecks) + " ₽";
    }

    private static String trimNote(String note) {
        if (note.length() <= 500) {
            return note;
        }
        return note.substring(0, 497) + "...";
    }

    private static boolean contains(List<Integer> amounts, int value) {
        return amounts.contains(value);
    }
}
