package com.surnekev.ticketing.service.receipt;

import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class ReceiptTextParserTest {

    private static final Instant CREATED = Instant.parse("2026-12-25T12:00:00Z");

    @Test
    void readsSberTransferReceipt() {
        String text = """
                Чек по операции
                Перевод клиенту СберБанка
                25.12.2026 18:20:31
                Сумма перевода
                2 500,00 ₽
                """;

        ReceiptCheckResult result = ReceiptTextParser.parse(text, 250_000, CREATED);

        assertThat(result.status()).isEqualTo(ReceiptCheckResult.RECOGNIZED);
        assertThat(result.amountCents()).isEqualTo(250_000);
        assertThat(result.amountMatches()).isTrue();
        assertThat(result.paidAt()).isEqualTo(Instant.parse("2026-12-25T15:20:31Z"));
        assertThat(result.note()).contains("совпадает");
        assertThat(result.accepted()).isTrue();
    }

    @Test
    void flagsAmountMismatch() {
        String text = """
                Квитанция
                Банк получателя
                Сумма 1 000,00 руб
                25 декабря 2026 18:20
                """;

        ReceiptCheckResult result = ReceiptTextParser.parse(text, 250_000, CREATED);

        assertThat(result.status()).isEqualTo(ReceiptCheckResult.RECOGNIZED);
        assertThat(result.amountCents()).isEqualTo(100_000);
        assertThat(result.amountMatches()).isFalse();
        assertThat(result.note()).contains("не совпадает");
        assertThat(result.accepted()).isFalse();
    }

    @Test
    void rejectsUnrelatedScreenshotText() {
        ReceiptCheckResult result = ReceiptTextParser.parse(
                "Список покупок молоко хлеб яблоки 3 штуки на завтрак",
                250_000,
                CREATED
        );

        assertThat(result.status()).isEqualTo(ReceiptCheckResult.NOT_RECEIPT);
        assertThat(result.amountMatches()).isNull();
        assertThat(result.accepted()).isFalse();
        assertThat(result.note()).doesNotContain("сохранён");
    }

    @Test
    void acceptsTipsReceiptWithServiceFee() {
        String text = "tips.tips Спасибо! 2 675 ₽";

        ReceiptCheckResult result = ReceiptTextParser.parse(text, 250_000, CREATED, true);

        assertThat(result.accepted()).isTrue();
        assertThat(result.amountCents()).isEqualTo(267_500);
        assertThat(ReceiptTextParser.parse(text, 250_000, CREATED).accepted()).isFalse();
        assertThat(ReceiptTextParser.parse("tips.tips Спасибо! 3 500 ₽", 250_000, CREATED, true).accepted()).isFalse();
    }

    @Test
    void treatsShortTextAsUnreadable() {
        ReceiptCheckResult result = ReceiptTextParser.parse("фото", 250_000, CREATED);
        assertThat(result.status()).isEqualTo(ReceiptCheckResult.UNREADABLE);
    }

    @Test
    void prefersOrderAmountWhenSeveralNumbersArePresent() {
        String text = """
                Чек СБП
                Комиссия 0,00 ₽
                Сумма операции 2 500 ₽
                Карта получателя
                """;

        ReceiptCheckResult result = ReceiptTextParser.parse(text, 250_000, CREATED);

        assertThat(result.amountCents()).isEqualTo(250_000);
        assertThat(result.amountMatches()).isTrue();
    }
}
