package com.surnekev.ticketing.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.surnekev.ticketing.domain.AdminUser;
import com.surnekev.ticketing.domain.Concert;
import com.surnekev.ticketing.domain.HallScheme;
import com.surnekev.ticketing.domain.HallSchemeStatus;
import com.surnekev.ticketing.domain.Organizer;
import com.surnekev.ticketing.domain.SchemeRequest;
import com.surnekev.ticketing.domain.SchemeRequestFile;
import com.surnekev.ticketing.domain.SchemeRequestStatus;
import com.surnekev.ticketing.dto.HallSchemeDto;
import com.surnekev.ticketing.dto.HallSchemeRequest;
import com.surnekev.ticketing.dto.SchemeRequestDto;
import com.surnekev.ticketing.repository.ConcertRepository;
import com.surnekev.ticketing.repository.HallSchemeRepository;
import com.surnekev.ticketing.repository.SchemeRequestFileRepository;
import com.surnekev.ticketing.repository.SchemeRequestRepository;
import com.surnekev.ticketing.service.scheme.SchemeSourceRenderer;
import com.surnekev.ticketing.service.scheme.SvgSanitizer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
@Slf4j
public class SchemeRequestService {

    public static final long MAX_FILE_BYTES = 10L * 1024 * 1024;
    public static final int MAX_FILES = 5;
    private static final int MAX_BACKGROUND_CHARS = 7_500_000;
    private static final Pattern EMAIL = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");

    private final SchemeRequestRepository requestRepository;
    private final SchemeRequestFileRepository fileRepository;
    private final HallSchemeRepository hallSchemeRepository;
    private final ConcertRepository concertRepository;
    private final ConcertAccess concertAccess;
    private final HallSchemeService hallSchemeService;
    private final SchemeSourceRenderer renderer;
    private final SvgSanitizer sanitizer;
    private final EmailService emailService;
    private final ObjectMapper objectMapper;

    @Value("${file.upload.directory:uploads}")
    private String uploadDir;

    public record StoredFile(SchemeRequestFile file, Resource resource) {
    }

    private record IncomingFile(String originalName, String contentType, String extension, byte[] content) {
    }

    private record ByteArrayMultipartFile(String originalName, String contentType, byte[] content) implements MultipartFile {
        @Override
        public String getName() {
            return "file";
        }

        @Override
        public String getOriginalFilename() {
            return originalName;
        }

        @Override
        public String getContentType() {
            return contentType;
        }

        @Override
        public boolean isEmpty() {
            return content.length == 0;
        }

        @Override
        public long getSize() {
            return content.length;
        }

        @Override
        public byte[] getBytes() {
            return content;
        }

        @Override
        public java.io.InputStream getInputStream() {
            return new ByteArrayInputStream(content);
        }

        @Override
        public void transferTo(java.io.File dest) throws IOException {
            Files.write(dest.toPath(), content);
        }
    }

    @Transactional
    public SchemeRequestDto create(String title, String comment, String contactEmail, Long concertId,
                                   List<MultipartFile> files) {
        AdminUser user = requireUser();
        if (title == null || title.isBlank()) {
            throw new IllegalArgumentException("Укажите название площадки или схемы");
        }
        if (title.trim().length() > 255) {
            throw new IllegalArgumentException("Название длиннее 255 символов");
        }
        if (comment != null && comment.length() > 5000) {
            throw new IllegalArgumentException("Комментарий длиннее 5000 символов");
        }

        Organizer organizer = user.getOrganizer();
        String email = contactEmail == null ? "" : contactEmail.trim();
        if (email.isBlank() && organizer != null && organizer.getEmail() != null) {
            email = organizer.getEmail().trim();
        }
        if (!email.isBlank() && (!EMAIL.matcher(email).matches() || email.length() > 255)) {
            throw new IllegalArgumentException("Укажите корректную контактную почту");
        }

        Concert concert = null;
        if (concertId != null) {
            concertAccess.assertCanManage(concertId);
            concert = concertRepository.findById(concertId)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Мероприятие не найдено"));
        }

        List<MultipartFile> uploaded = files == null ? List.of() : files.stream()
                .filter(file -> file != null && !file.isEmpty())
                .toList();
        if (uploaded.size() > MAX_FILES) {
            throw new IllegalArgumentException("Можно приложить не больше " + MAX_FILES + " файлов");
        }
        List<IncomingFile> incoming = new ArrayList<>();
        for (MultipartFile file : uploaded) {
            incoming.add(validateFile(file));
        }

        Instant now = Instant.now();
        SchemeRequest request = SchemeRequest.builder()
                .organizer(organizer)
                .concert(concert)
                .title(title.trim())
                .comment(comment == null || comment.isBlank() ? null : comment.trim())
                .contactEmail(email.isBlank() ? null : email)
                .status(SchemeRequestStatus.NEW)
                .createdBy(user.getUsername())
                .createdAt(now)
                .updatedAt(now)
                .build();
        request = requestRepository.save(request);

        List<SchemeRequestFile> savedFiles = new ArrayList<>();
        List<EmailService.MailAttachment> attachments = new ArrayList<>();
        for (IncomingFile file : incoming) {
            SchemeRequestFile entity = fileRepository.save(SchemeRequestFile.builder()
                    .request(request)
                    .filePath("database:scheme-requests/" + UUID.randomUUID() + file.extension())
                    .originalName(file.originalName())
                    .contentType(file.contentType())
                    .sizeBytes(file.content().length)
                    .content(file.content())
                    .build());
            savedFiles.add(entity);
            attachments.add(new EmailService.MailAttachment(file.originalName(), file.content(), file.contentType()));
        }

        SchemeRequest saved = request;
        SchemeRequestDto dto = toDto(saved, savedFiles);
        String organizerName = organizer == null ? user.getUsername() : organizer.getName();
        String organizerPhone = organizer == null ? null : organizer.getPhone();
        String organizerEmail = organizer == null ? null : organizer.getEmail();
        String concertTitle = concert == null ? null : concert.getTitle();
        afterCommit(() -> emailService.sendSchemeRequestToAdmin(
                saved.getId(), organizerName, organizerPhone, organizerEmail,
                saved.getContactEmail(), saved.getTitle(), saved.getComment(), concertTitle, attachments));
        return dto;
    }

    @Transactional(readOnly = true)
    public List<SchemeRequestDto> list(String status) {
        AdminUser user = requireUser();
        List<SchemeRequest> requests;
        if (concertAccess.isPlatformStaff(user)) {
            requests = requestRepository.findAllByOrderByCreatedAtDesc();
        } else if (user.getOrganizer() != null) {
            requests = requestRepository.findByOrganizerIdOrderByCreatedAtDesc(user.getOrganizer().getId());
        } else {
            requests = requestRepository.findByCreatedByOrderByCreatedAtDesc(user.getUsername());
        }
        SchemeRequestStatus filter = status == null || status.isBlank() || "ALL".equalsIgnoreCase(status)
                ? null
                : parseStatus(status);
        return requests.stream()
                .filter(request -> filter == null || request.getStatus() == filter)
                .map(request -> toDto(request, fileRepository.findByRequestIdOrderByIdAsc(request.getId())))
                .toList();
    }

    @Transactional(readOnly = true)
    public SchemeRequestDto get(Long id) {
        SchemeRequest request = requireVisible(id);
        return toDto(request, fileRepository.findByRequestIdOrderByIdAsc(id));
    }

    @Transactional(readOnly = true)
    public long countNew() {
        AdminUser user = requireUser();
        if (!concertAccess.isPlatformStaff(user)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Раздел доступен администратору и менеджеру");
        }
        return requestRepository.countByStatus(SchemeRequestStatus.NEW);
    }

    @Transactional(readOnly = true)
    public String defaultContactEmail() {
        AdminUser user = requireUser();
        Organizer organizer = user.getOrganizer();
        return organizer == null || organizer.getEmail() == null ? "" : organizer.getEmail();
    }

    @Transactional(readOnly = true)
    public StoredFile file(Long requestId, Long fileId) {
        requireVisible(requestId);
        SchemeRequestFile file = fileRepository.findByIdAndRequestId(fileId, requestId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Вложение не найдено"));
        byte[] content = readFile(file);
        return new StoredFile(file, new org.springframework.core.io.ByteArrayResource(content));
    }

    @Transactional
    public SchemeRequestDto updateStatus(Long id, SchemeRequestDto.StatusRequest body) {
        requireStaff();
        SchemeRequest request = find(id);
        if (body == null || body.status() == null) {
            throw new IllegalArgumentException("Укажите статус заявки");
        }
        SchemeRequestStatus next = parseStatus(body.status());
        SchemeRequestStatus previous = request.getStatus();
        String comment = body.adminComment() == null ? null : body.adminComment().trim();
        if (comment != null && comment.length() > 5000) {
            throw new IllegalArgumentException("Комментарий длиннее 5000 символов");
        }

        if (next == SchemeRequestStatus.DONE) {
            HallScheme scheme = request.getScheme();
            if (scheme == null) {
                throw new IllegalArgumentException("Сначала привяжите к заявке схему из библиотеки");
            }
            if (scheme.getStatus() != HallSchemeStatus.PUBLISHED) {
                throw new IllegalArgumentException("Отметить заявку готовой можно после публикации привязанной схемы");
            }
        }
        if (next == SchemeRequestStatus.REJECTED && (comment == null || comment.isBlank())
                && (request.getAdminComment() == null || request.getAdminComment().isBlank())) {
            throw new IllegalArgumentException("Укажите комментарий для организатора");
        }

        request.setStatus(next);
        if (comment != null) {
            request.setAdminComment(comment.isBlank() ? null : comment);
        }
        request.setUpdatedAt(Instant.now());
        requestRepository.save(request);

        if (next != previous && request.getContactEmail() != null && !request.getContactEmail().isBlank()) {
            String email = request.getContactEmail();
            String title = request.getTitle();
            Long requestId = request.getId();
            if (next == SchemeRequestStatus.DONE) {
                String schemeName = request.getScheme().getName();
                afterCommit(() -> emailService.sendSchemeRequestDone(requestId, email, title, schemeName));
            } else if (next == SchemeRequestStatus.REJECTED) {
                String adminComment = request.getAdminComment();
                afterCommit(() -> emailService.sendSchemeRequestRejected(requestId, email, title, adminComment));
            }
        }
        return toDto(request, fileRepository.findByRequestIdOrderByIdAsc(id));
    }

    @Transactional
    public SchemeRequestDto linkScheme(Long id, Long schemeId) {
        requireStaff();
        SchemeRequest request = find(id);
        if (schemeId == null) {
            request.setScheme(null);
        } else {
            HallScheme scheme = hallSchemeRepository.findById(schemeId)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Схема не найдена"));
            request.setScheme(scheme);
        }
        if (request.getStatus() == SchemeRequestStatus.NEW && schemeId != null) {
            request.setStatus(SchemeRequestStatus.IN_PROGRESS);
        }
        request.setUpdatedAt(Instant.now());
        requestRepository.save(request);
        return toDto(request, fileRepository.findByRequestIdOrderByIdAsc(id));
    }

    /**
     * Создаёт черновик схемы по заявке. SVG-образец импортируется,
     * изображение или первая страница PDF ставится фоном холста редактора.
     */
    @Transactional
    public HallSchemeDto createScheme(Long id, Long backgroundFileId) {
        requireStaff();
        SchemeRequest request = find(id);
        List<SchemeRequestFile> files = fileRepository.findByRequestIdOrderByIdAsc(id);

        HallSchemeDto created;
        SchemeRequestFile svgFile = files.stream()
                .filter(file -> "image/svg+xml".equals(file.getContentType()))
                .findFirst()
                .orElse(null);
        if (svgFile != null && backgroundFileId == null) {
            byte[] content = readFile(svgFile);
            MultipartFile multipart = new ByteArrayMultipartFile(svgFile.getOriginalName(), "image/svg+xml", content);
            created = hallSchemeService.importSvg(multipart, request.getTitle(), request.getTitle(), null,
                    "Создано по заявке №" + request.getId(), null);
        } else {
            created = hallSchemeService.create(new HallSchemeRequest(request.getTitle(), request.getTitle(), null,
                    "Создано по заявке №" + request.getId(), null));
            SchemeRequestFile background = chooseBackground(files, backgroundFileId);
            if (background != null) {
                applyBackground(created.id(), background);
            }
        }

        HallScheme scheme = hallSchemeRepository.findById(created.id())
                .orElseThrow(() -> new IllegalStateException("Созданная схема не найдена"));
        request.setScheme(scheme);
        if (request.getStatus() == SchemeRequestStatus.NEW) {
            request.setStatus(SchemeRequestStatus.IN_PROGRESS);
        }
        request.setUpdatedAt(Instant.now());
        requestRepository.save(request);
        return hallSchemeService.get(created.id());
    }

    private void applyBackground(Long schemeId, SchemeRequestFile file) {
        try {
            byte[] content = readFile(file);
            String dataUrl;
            if ("application/pdf".equals(file.getContentType())) {
                dataUrl = pdfFirstPage(content);
            } else if (file.getContentType().startsWith("image/") && !"image/svg+xml".equals(file.getContentType())) {
                dataUrl = imageDataUrl(content, file.getContentType());
            } else {
                return;
            }
            if (dataUrl == null) {
                return;
            }
            HallScheme scheme = hallSchemeRepository.findById(schemeId).orElseThrow();
            ObjectNode source = (ObjectNode) objectMapper.readTree(
                    scheme.getSourceJson() == null ? renderer.initialEditorSource() : scheme.getSourceJson());
            if (!"editor".equals(source.path("mode").asText("editor"))) {
                return;
            }
            ObjectNode background = source.putObject("background");
            background.put("dataUrl", dataUrl);
            background.put("visible", true);
            background.put("opacity", 0.6);
            background.put("export", false);
            hallSchemeService.saveSource(schemeId, source);
        } catch (Exception ex) {
            log.warn("Не удалось поставить образец заявки фоном схемы {}: {}", schemeId, ex.getMessage());
        }
    }

    private SchemeRequestFile chooseBackground(List<SchemeRequestFile> files, Long backgroundFileId) {
        if (backgroundFileId != null) {
            return files.stream().filter(file -> file.getId().equals(backgroundFileId)).findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("Вложение не найдено в этой заявке"));
        }
        return files.stream()
                .filter(file -> file.getContentType().startsWith("image/") && !"image/svg+xml".equals(file.getContentType()))
                .findFirst()
                .orElseGet(() -> files.stream()
                        .filter(file -> "application/pdf".equals(file.getContentType()))
                        .findFirst()
                        .orElse(null));
    }

    private String imageDataUrl(byte[] content, String contentType) throws IOException {
        String encoded = "data:" + contentType + ";base64," + Base64.getEncoder().encodeToString(content);
        if (encoded.length() <= MAX_BACKGROUND_CHARS) {
            return encoded;
        }
        BufferedImage image = ImageIO.read(new ByteArrayInputStream(content));
        if (image == null) {
            return null;
        }
        return scaledJpeg(image);
    }

    private String pdfFirstPage(byte[] content) throws IOException {
        try (PDDocument document = PDDocument.load(content)) {
            if (document.getNumberOfPages() == 0) {
                return null;
            }
            BufferedImage image = new PDFRenderer(document).renderImageWithDPI(0, 110, ImageType.RGB);
            return scaledJpeg(image);
        }
    }

    private String scaledJpeg(BufferedImage image) throws IOException {
        int maxSide = 2400;
        double scale = Math.min(1.0, (double) maxSide / Math.max(image.getWidth(), image.getHeight()));
        int width = Math.max(1, (int) Math.round(image.getWidth() * scale));
        int height = Math.max(1, (int) Math.round(image.getHeight() * scale));
        BufferedImage output = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = output.createGraphics();
        graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        graphics.setColor(java.awt.Color.WHITE);
        graphics.fillRect(0, 0, width, height);
        graphics.drawImage(image, 0, 0, width, height, null);
        graphics.dispose();
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        ImageIO.write(output, "jpeg", bytes);
        String dataUrl = "data:image/jpeg;base64," + Base64.getEncoder().encodeToString(bytes.toByteArray());
        return dataUrl.length() <= MAX_BACKGROUND_CHARS ? dataUrl : null;
    }

    private IncomingFile validateFile(MultipartFile file) {
        if (file.getSize() > MAX_FILE_BYTES) {
            throw new IllegalArgumentException("Файл «" + safeName(file.getOriginalFilename()) + "» больше 10 МБ");
        }
        byte[] content;
        try {
            content = file.getBytes();
        } catch (IOException ex) {
            throw new IllegalArgumentException("Не удалось прочитать файл");
        }
        String name = safeName(file.getOriginalFilename());
        if (startsWith(content, new byte[]{(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A})) {
            return new IncomingFile(name, "image/png", ".png", content);
        }
        if (startsWith(content, new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF})) {
            return new IncomingFile(name, "image/jpeg", ".jpg", content);
        }
        if (content.length > 12 && startsWith(content, "RIFF".getBytes(StandardCharsets.US_ASCII))
                && new String(content, 8, 4, StandardCharsets.US_ASCII).equals("WEBP")) {
            return new IncomingFile(name, "image/webp", ".webp", content);
        }
        if (startsWith(content, "%PDF-".getBytes(StandardCharsets.US_ASCII))) {
            return new IncomingFile(name, "application/pdf", ".pdf", content);
        }
        String text = new String(content, StandardCharsets.UTF_8);
        if (Pattern.compile("(?i)<svg[\\s>/]").matcher(text).find()) {
            String sanitized = sanitizer.sanitize(text).svg();
            return new IncomingFile(name, "image/svg+xml", ".svg", sanitized.getBytes(StandardCharsets.UTF_8));
        }
        throw new IllegalArgumentException("Файл «" + name + "» не подходит. Можно приложить PNG, JPEG, WebP, PDF или SVG");
    }

    private static boolean startsWith(byte[] content, byte[] prefix) {
        if (content.length < prefix.length) {
            return false;
        }
        for (int i = 0; i < prefix.length; i++) {
            if (content[i] != prefix[i]) {
                return false;
            }
        }
        return true;
    }

    private static String safeName(String original) {
        if (original == null || original.isBlank()) {
            return "файл";
        }
        String name = Paths.get(original.replace('\\', '/')).getFileName().toString()
                .replaceAll("[\\r\\n\\t]", " ")
                .trim();
        if (name.isBlank()) {
            return "файл";
        }
        return name.length() > 255 ? name.substring(name.length() - 255) : name;
    }

    private byte[] readFile(SchemeRequestFile file) {
        if (file.getContent() != null && file.getContent().length > 0) {
            return file.getContent();
        }
        if (file.getFilePath() != null && file.getFilePath().startsWith("scheme-requests/")) {
            try {
                return Files.readAllBytes(resolveStoredPath(file.getFilePath()));
            } catch (IOException ex) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Файл вложения не найден");
            }
        }
        throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Файл вложения не найден");
    }

    private Path storageDirectory() {
        return uploadRoot().resolve("scheme-requests");
    }

    private Path uploadRoot() {
        return Paths.get(uploadDir).toAbsolutePath().normalize();
    }

    private Path resolveStoredPath(String relative) {
        Path root = uploadRoot();
        Path path = root.resolve(relative).normalize();
        if (!path.startsWith(storageDirectory())) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Файл вложения не найден");
        }
        return path;
    }

    private SchemeRequest requireVisible(Long id) {
        AdminUser user = requireUser();
        SchemeRequest request = find(id);
        if (concertAccess.isPlatformStaff(user)) {
            return request;
        }
        boolean ownOrganizer = request.getOrganizer() != null && user.getOrganizer() != null
                && request.getOrganizer().getId().equals(user.getOrganizer().getId());
        boolean ownAuthor = request.getOrganizer() == null && user.getUsername().equals(request.getCreatedBy());
        if (!ownOrganizer && !ownAuthor) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Заявка не найдена");
        }
        return request;
    }

    private SchemeRequest find(Long id) {
        return requestRepository.findDetailedById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Заявка не найдена"));
    }

    private AdminUser requireUser() {
        AdminUser user = concertAccess.currentUser();
        if (concertAccess.isPlatformStaff(user)) {
            return user;
        }
        boolean organizer = user.getRoles() != null && user.getRoles().stream()
                .anyMatch(role -> role.name().equals("ORGANIZER"));
        if (!organizer) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Заявки на схемы доступны организатору, администратору и менеджеру");
        }
        return user;
    }

    private void requireStaff() {
        AdminUser user = concertAccess.currentUser();
        if (!concertAccess.isPlatformStaff(user)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Действие доступно администратору и менеджеру");
        }
    }

    private SchemeRequestStatus parseStatus(String status) {
        try {
            return SchemeRequestStatus.valueOf(status.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Неизвестный статус заявки");
        }
    }

    private SchemeRequestDto toDto(SchemeRequest request, List<SchemeRequestFile> files) {
        Organizer organizer = request.getOrganizer();
        Concert concert = request.getConcert();
        HallScheme scheme = request.getScheme();
        Map<Long, SchemeRequestDto.FileDto> fileDtos = new LinkedHashMap<>();
        for (SchemeRequestFile file : files) {
            fileDtos.put(file.getId(), new SchemeRequestDto.FileDto(
                    file.getId(), file.getOriginalName(), file.getContentType(), file.getSizeBytes()));
        }
        return new SchemeRequestDto(
                request.getId(),
                organizer == null ? null : organizer.getId(),
                organizer == null ? null : organizer.getName(),
                organizer == null ? null : organizer.getPhone(),
                concert == null ? null : concert.getId(),
                concert == null ? null : concert.getTitle(),
                request.getTitle(),
                request.getComment(),
                request.getContactEmail(),
                request.getStatus().name(),
                request.getAdminComment(),
                scheme == null ? null : scheme.getId(),
                scheme == null ? null : scheme.getName(),
                scheme == null ? null : scheme.getStatus().name(),
                request.getCreatedBy(),
                request.getCreatedAt(),
                request.getUpdatedAt(),
                new ArrayList<>(fileDtos.values())
        );
    }

    private void afterCommit(Runnable action) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    try {
                        action.run();
                    } catch (Exception ex) {
                        log.error("Не удалось отправить уведомление по заявке на схему", ex);
                    }
                }
            });
        } else {
            try {
                action.run();
            } catch (Exception ex) {
                log.error("Не удалось отправить уведомление по заявке на схему", ex);
            }
        }
    }
}
