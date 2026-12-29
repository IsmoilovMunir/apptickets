package com.surnekev.ticketing.service.receipt;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class ReceiptOcrServiceTest {

    @TempDir
    Path tempDir;

    @Test
    void recognizesSyntheticReceiptImage() throws Exception {
        assumeTrue(nativeOcrAvailable(), "Tesseract library is not available");

        Path image = tempDir.resolve("receipt.png");
        BufferedImage canvas = new BufferedImage(900, 520, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = canvas.createGraphics();
        graphics.setColor(Color.WHITE);
        graphics.fillRect(0, 0, canvas.getWidth(), canvas.getHeight());
        graphics.setColor(Color.BLACK);
        graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        graphics.setFont(cyrillicFont());
        graphics.drawString("Чек по операции", 40, 70);
        graphics.drawString("Перевод клиенту СберБанка", 40, 120);
        graphics.drawString("25.12.2026 18:20", 40, 170);
        graphics.drawString("Сумма перевода", 40, 230);
        graphics.drawString("2 500,00 руб", 40, 280);
        graphics.dispose();
        ImageIO.write(canvas, "png", image.toFile());

        ReceiptOcrService service = new ReceiptOcrService();
        service.init();
        ReceiptCheckResult result = service.recognize(
                image,
                "image/png",
                250_000,
                Instant.parse("2026-12-25T12:00:00Z")
        );

        assertThat(result.status()).isIn(ReceiptCheckResult.RECOGNIZED, ReceiptCheckResult.PARTIAL);
        if (result.amountCents() != null) {
            assertThat(result.amountCents()).isEqualTo(250_000);
            assertThat(result.amountMatches()).isTrue();
        }
    }

    private Font cyrillicFont() {
        for (String name : new String[] { "Arial Unicode MS", "Arial", "PT Sans", "SansSerif" }) {
            Font font = new Font(name, Font.PLAIN, 28);
            if (font.canDisplay('Ч') && font.canDisplay('ё')) {
                return font;
            }
        }
        return new Font(Font.SANS_SERIF, Font.PLAIN, 28);
    }

    private boolean nativeOcrAvailable() {
        return new java.io.File("/opt/homebrew/lib/libtesseract.dylib").isFile()
                || new java.io.File("/usr/local/lib/libtesseract.dylib").isFile()
                || new java.io.File("/usr/lib/libtesseract.so").isFile();
    }
}
