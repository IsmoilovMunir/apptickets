package com.surnekev.ticketing.service.receipt;

import java.time.Instant;

public record ReceiptCheckResult(
        String status,
        Integer amountCents,
        Instant paidAt,
        Boolean amountMatches,
        String note
) {
    public static final String RECOGNIZED = "RECOGNIZED";
    public static final String PARTIAL = "PARTIAL";
    public static final String NOT_RECEIPT = "NOT_RECEIPT";
    public static final String UNREADABLE = "UNREADABLE";
    public static final String UNAVAILABLE = "UNAVAILABLE";

    public static ReceiptCheckResult unavailable() {
        return new ReceiptCheckResult(
                UNAVAILABLE,
                null,
                null,
                null,
                "Не удалось проверить чек. Добавьте файл ещё раз."
        );
    }

    public static ReceiptCheckResult unreadable() {
        return new ReceiptCheckResult(
                UNREADABLE,
                null,
                null,
                null,
                "Не удалось прочитать чек. Добавьте новый чек перевода."
        );
    }

    public boolean accepted() {
        return acceptedStored(status, amountMatches);
    }

    public static boolean acceptedStored(String status, Boolean amountMatches) {
        if (status == null || status.isBlank()) {
            return true;
        }
        return RECOGNIZED.equals(status) && Boolean.TRUE.equals(amountMatches);
    }

    public String rejectMessage(Integer orderAmountCents) {
        if (NOT_RECEIPT.equals(status)) {
            return "Файл не похож на чек перевода. Добавьте новый чек.";
        }
        if (UNREADABLE.equals(status)) {
            return "Не удалось прочитать чек. Добавьте новый чек перевода.";
        }
        if (PARTIAL.equals(status)) {
            return "На чеке не найдена сумма. Добавьте новый чек перевода.";
        }
        if (UNAVAILABLE.equals(status)) {
            return "Не удалось проверить чек. Добавьте файл ещё раз.";
        }
        if (Boolean.FALSE.equals(amountMatches)) {
            return "Сумма на чеке не совпадает с суммой заказа. Добавьте новый чек.";
        }
        if (orderAmountCents != null && amountCents == null) {
            return "На чеке не найдена сумма. Добавьте новый чек перевода.";
        }
        return "Чек не прошёл проверку. Добавьте новый чек перевода.";
    }
}
