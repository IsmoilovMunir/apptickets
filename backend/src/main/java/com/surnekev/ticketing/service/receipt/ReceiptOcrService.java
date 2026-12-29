package com.surnekev.ticketing.service.receipt;

import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import net.sourceforge.tess4j.Tesseract;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.stereotype.Service;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;

@Service
@Slf4j
public class ReceiptOcrService {

    private static final int MIN_PDF_TEXT = 40;
    private static final int MAX_SIDE = 2000;

    private final Object ocrLock = new Object();
    private Path tessDataDir;
    private volatile boolean ocrReady;

    @PostConstruct
    void init() {
        configureNativeLibraryPath();
        try {
            tessDataDir = Files.createTempDirectory("apptickets-tessdata");
            copyModel("rus.traineddata");
            copyModel("eng.traineddata");
            ocrReady = Files.isRegularFile(tessDataDir.resolve("rus.traineddata"))
                    && Files.isRegularFile(tessDataDir.resolve("eng.traineddata"));
        } catch (Exception ex) {
            ocrReady = false;
            log.warn("Не удалось подготовить модели распознавания чека", ex);
        }
    }

    public ReceiptCheckResult recognize(Path file, String contentType, Integer orderAmountCents, Instant orderCreatedAt) {
        return recognize(file, contentType, orderAmountCents, orderCreatedAt, false);
    }

    public ReceiptCheckResult recognize(Path file, String contentType, Integer orderAmountCents, Instant orderCreatedAt, boolean tipsAllowed) {
        try {
            String text = extractText(file, contentType);
            return ReceiptTextParser.parse(text, orderAmountCents, orderCreatedAt, tipsAllowed);
        } catch (UnsatisfiedLinkError | Exception ex) {
            log.warn("Не удалось распознать чек {}: {}", file.getFileName(), ex.toString());
            return ReceiptCheckResult.unavailable();
        }
    }

    private String extractText(Path file, String contentType) throws Exception {
        if (contentType != null && contentType.contains("pdf")) {
            return extractPdf(file);
        }
        return ocrImageFile(file);
    }

    private String extractPdf(Path file) throws Exception {
        try (PDDocument document = PDDocument.load(file.toFile())) {
            if (document.getNumberOfPages() == 0) {
                return "";
            }
            PDFTextStripper stripper = new PDFTextStripper();
            stripper.setStartPage(1);
            stripper.setEndPage(Math.min(2, document.getNumberOfPages()));
            String text = stripper.getText(document);
            if (compactLength(text) >= MIN_PDF_TEXT) {
                return text;
            }
            PDFRenderer renderer = new PDFRenderer(document);
            StringBuilder ocr = new StringBuilder();
            int pages = Math.min(2, document.getNumberOfPages());
            for (int page = 0; page < pages; page++) {
                BufferedImage image = renderer.renderImageWithDPI(page, 200, ImageType.RGB);
                ocr.append(ocrImage(image)).append('\n');
            }
            return ocr.toString();
        }
    }

    private String ocrImageFile(Path file) throws Exception {
        BufferedImage image = ImageIO.read(file.toFile());
        if (image != null) {
            return ocrImage(image);
        }
        return ocrFile(file);
    }

    private String ocrImage(BufferedImage image) throws Exception {
        return ocrFile(scale(image));
    }

    private String ocrFile(Object source) throws Exception {
        if (!ocrReady) {
            throw new IllegalStateException("OCR недоступен");
        }
        synchronized (ocrLock) {
            Tesseract tesseract = new Tesseract();
            tesseract.setDatapath(tessDataDir.toAbsolutePath().toString());
            tesseract.setLanguage("rus+eng");
            tesseract.setPageSegMode(3);
            tesseract.setOcrEngineMode(1);
            if (source instanceof Path path) {
                return tesseract.doOCR(path.toFile());
            }
            return tesseract.doOCR((BufferedImage) source);
        }
    }

    private BufferedImage scale(BufferedImage source) {
        int width = source.getWidth();
        int height = source.getHeight();
        int longest = Math.max(width, height);
        if (longest <= MAX_SIDE) {
            return source;
        }
        double scale = (double) MAX_SIDE / longest;
        int nextWidth = Math.max(1, (int) Math.round(width * scale));
        int nextHeight = Math.max(1, (int) Math.round(height * scale));
        BufferedImage scaled = new BufferedImage(nextWidth, nextHeight, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = scaled.createGraphics();
        graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        graphics.drawImage(source, 0, 0, nextWidth, nextHeight, null);
        graphics.dispose();
        return scaled;
    }

    private void copyModel(String name) throws IOException {
        Path target = tessDataDir.resolve(name);
        try (InputStream input = openModel(name)) {
            if (input == null) {
                throw new IOException("Нет модели " + name);
            }
            Files.copy(input, target);
        }
    }

    private InputStream openModel(String name) throws IOException {
        InputStream classpath = getClass().getResourceAsStream("/tessdata/" + name);
        if (classpath != null) {
            return classpath;
        }
        for (Path candidate : List.of(
                Path.of("src/main/resources/tessdata", name),
                Path.of("backend/src/main/resources/tessdata", name),
                Path.of("/opt/homebrew/share/tessdata", name),
                Path.of("/usr/local/share/tessdata", name),
                Path.of("/usr/share/tesseract-ocr/5/tessdata", name),
                Path.of("/usr/share/tessdata", name)
        )) {
            if (Files.isRegularFile(candidate)) {
                return Files.newInputStream(candidate);
            }
        }
        return null;
    }

    private static int compactLength(String text) {
        return text == null ? 0 : text.replaceAll("\\s+", "").length();
    }

    private static void configureNativeLibraryPath() {
        String extra = "/opt/homebrew/lib:/usr/local/lib:/usr/lib:/usr/lib/x86_64-linux-gnu:/usr/lib/aarch64-linux-gnu";
        String current = System.getProperty("jna.library.path");
        if (current == null || current.isBlank()) {
            System.setProperty("jna.library.path", extra);
            return;
        }
        if (!current.contains("/opt/homebrew/lib")) {
            System.setProperty("jna.library.path", extra + ":" + current);
        }
    }
}
