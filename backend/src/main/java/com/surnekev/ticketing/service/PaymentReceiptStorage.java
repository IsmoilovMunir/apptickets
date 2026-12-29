package com.surnekev.ticketing.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Locale;
import java.util.UUID;

@Service
public class PaymentReceiptStorage {

    public static final long MAX_BYTES = 8L * 1024 * 1024;

    private final Path receiptDirectory;

    public PaymentReceiptStorage(
            @Value("${file.upload.directory:uploads}") String uploadDir,
            @Value("${file.upload.private-directory:}") String privateDir) {
        Path publicRoot = Paths.get(uploadDir).toAbsolutePath().normalize();
        Path root;
        if (privateDir == null || privateDir.isBlank()) {
            Path parent = publicRoot.getParent() == null ? publicRoot : publicRoot.getParent();
            root = parent.resolve(publicRoot.getFileName().toString() + "-private");
        } else {
            root = Paths.get(privateDir).toAbsolutePath().normalize();
        }
        if (root.startsWith(publicRoot)) {
            throw new IllegalStateException("Закрытый каталог чеков должен лежать вне публичных загрузок");
        }
        this.receiptDirectory = root.resolve("receipts");
        try {
            Files.createDirectories(this.receiptDirectory);
        } catch (IOException ex) {
            throw new IllegalStateException("Не удалось создать закрытый каталог чеков", ex);
        }
    }

    public PreparedReceipt prepare(MultipartFile file) throws IOException {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("Прикрепите чек перевода");
        }
        if (file.getSize() > MAX_BYTES) {
            throw new IllegalArgumentException("Чек должен быть не больше 8 МБ");
        }
        byte[] bytes = file.getBytes();
        return new PreparedReceipt(bytes, detect(bytes));
    }

    public StoredReceipt store(UUID reservationId, MultipartFile file) throws IOException {
        return store(reservationId, prepare(file));
    }

    public StoredReceipt store(UUID reservationId, PreparedReceipt prepared) throws IOException {
        String filename = reservationId + "-" + UUID.randomUUID() + prepared.type().extension();
        Path target = receiptDirectory.resolve(filename).normalize();
        if (!target.startsWith(receiptDirectory)) {
            throw new IllegalArgumentException("Некорректное имя файла");
        }
        Files.write(target, prepared.bytes());
        return new StoredReceipt(filename, prepared.type().contentType());
    }

    public Path resolve(String storedName) {
        if (storedName == null || storedName.isBlank() || storedName.contains("..") || storedName.contains("/") || storedName.contains("\\")) {
            throw new IllegalArgumentException("Чек не найден");
        }
        Path target = receiptDirectory.resolve(storedName).normalize();
        if (!target.startsWith(receiptDirectory) || !Files.isRegularFile(target)) {
            throw new IllegalArgumentException("Чек не найден");
        }
        return target;
    }

    public void deleteQuietly(String storedName) {
        if (storedName == null || storedName.isBlank()) {
            return;
        }
        try {
            Files.deleteIfExists(resolve(storedName));
        } catch (Exception ignored) {
            // Старый файл можно оставить: новый чек уже сохранён.
        }
    }

    public DetectedType detect(byte[] bytes) {
        if (bytes == null || bytes.length < 12) {
            throw new IllegalArgumentException("Файл чека повреждён или пуст");
        }
        if (bytes[0] == (byte) 0xFF && bytes[1] == (byte) 0xD8 && bytes[2] == (byte) 0xFF) {
            return new DetectedType("image/jpeg", ".jpg");
        }
        if (bytes[0] == (byte) 0x89 && bytes[1] == 0x50 && bytes[2] == 0x4E && bytes[3] == 0x47) {
            return new DetectedType("image/png", ".png");
        }
        if (bytes[0] == 'R' && bytes[1] == 'I' && bytes[2] == 'F' && bytes[3] == 'F'
                && bytes[8] == 'W' && bytes[9] == 'E' && bytes[10] == 'B' && bytes[11] == 'P') {
            return new DetectedType("image/webp", ".webp");
        }
        if (bytes[0] == '%' && bytes[1] == 'P' && bytes[2] == 'D' && bytes[3] == 'F') {
            return new DetectedType("application/pdf", ".pdf");
        }
        throw new IllegalArgumentException("Нужен чек в формате JPEG, PNG, WEBP или PDF");
    }

    public record PreparedReceipt(byte[] bytes, DetectedType type) {
    }

    public record StoredReceipt(String storedName, String contentType) {
    }

    public record DetectedType(String contentType, String extension) {
        public DetectedType {
            contentType = contentType.toLowerCase(Locale.ROOT);
        }
    }
}
