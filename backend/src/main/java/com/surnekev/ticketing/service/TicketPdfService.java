package com.surnekev.ticketing.service;

import com.openhtmltopdf.pdfboxout.PdfRendererBuilder;
import com.surnekev.ticketing.domain.Seat;
import com.surnekev.ticketing.domain.Ticket;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.util.HtmlUtils;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Base64;
import java.util.List;
import java.util.Locale;

@Service
@Slf4j
public class TicketPdfService {

    private static final ZoneId MOSCOW_ZONE = ZoneId.of("Europe/Moscow");
    private static final DateTimeFormatter DATE_TIME_FORMATTER =
            DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm").withZone(MOSCOW_ZONE);

    private static final String LIME = "#DBFF07";

    /**
     * Страница PDF — лист A4 книжной ориентации (210 × 297 мм).
     * Сам билет остаётся полосой шириной A4 вверху листа, поэтому
     * диалог печати выбирает книжную бумагу, а не альбомную.
     */
    private static final float PAGE_WIDTH_MM = 210f;
    private static final float PAGE_HEIGHT_MM = 297f;
    static final float PAGE_WIDTH_PT = PAGE_WIDTH_MM / 25.4f * 72f;
    static final float PAGE_HEIGHT_PT = PAGE_HEIGHT_MM / 25.4f * 72f;

    private static final String SHORT_RULES = """
            <table class="rules-cols">
              <tr>
                <td>
                  <h3>Билеты</h3>
                  <ul>
                    <li>Билет на одно лицо. Покажите QR-код или распечатку на входе.</li>
                    <li>Не копируйте, не перепродавайте и не публикуйте фото билета.</li>
                    <li>Организатор не отвечает за билеты, купленные вне официальных каналов.</li>
                    <li>Повторно скачать билет можно из письма или у поддержки.</li>
                  </ul>
                  <h3>На мероприятии</h3>
                  <ul>
                    <li>Занимайте своё место и храните билет до конца вечера.</li>
                    <li>Соблюдайте правила площадки и нормы этикета.</li>
                  </ul>
                  <h3>Нельзя проносить</h3>
                  <ul>
                    <li>оружие, пиротехнику и легковоспламеняющиеся жидкости;</li>
                    <li>алкоголь, еду и крупные предметы.</li>
                  </ul>
                </td>
                <td>
                  <h3>Дети</h3>
                  <ul>
                    <li>С 14 до 16 лет — только с отдельным билетом.</li>
                    <li>Сопровождающие отвечают за безопасность и поведение детей.</li>
                  </ul>
                  <h3>Съёмка</h3>
                  <ul>
                    <li>Фото- и видеосъёмка разрешена.</li>
                    <li>Покупая билет, вы соглашаетесь на съёмку и использование материалов с вашим участием в публикациях организатора.</li>
                  </ul>
                  <h3>Дополнительно</h3>
                  <ul>
                    <li>Уважайте персонал и имущество. Не передвигайте мебель без разрешения.</li>
                    <li>При нарушении правил гостя могут попросить уйти без возврата стоимости билета.</li>
                  </ul>
                  <p class="rules-footer">Возврат билетов: www.appticket.ru</p>
                </td>
              </tr>
            </table>
            """;

    private record FontFiles(String regular, String bold) {}

    private static final List<FontFiles> FONT_CANDIDATES = List.of(
            new FontFiles(
                    "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf",
                    "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf"),
            new FontFiles(
                    "/System/Library/Fonts/Supplemental/Arial.ttf",
                    "/System/Library/Fonts/Supplemental/Arial Bold.ttf"),
            new FontFiles(
                    "/Library/Fonts/Arial Unicode.ttf",
                    "/System/Library/Fonts/Supplemental/Arial Bold.ttf")
    );

    private String cachedFontFaceCss;
    private String cachedLogoSrc;
    private boolean fontWarningLogged;

    public byte[] renderTicket(Ticket ticket, byte[] qrPng) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PdfRendererBuilder builder = new PdfRendererBuilder();
            builder.useFastMode();
            builder.useDefaultPageSize(PAGE_WIDTH_MM, PAGE_HEIGHT_MM, PdfRendererBuilder.PageSizeUnits.MM);
            builder.withHtmlContent(buildHtml(ticket, qrPng), null);
            builder.toStream(out);
            builder.run();
            return out.toByteArray();
        } catch (Exception ex) {
            Seat seat = ticket.getSeat();
            var reservation = ticket.getReservation();
            log.error(
                    "Failed to render PDF for ticket {} (reservation {}, seat table {}, chair {}, QR present: {}). Cause: {}",
                    ticket.getId(),
                    reservation != null ? reservation.getId() : null,
                    seat != null ? seat.getTableNumber() : null,
                    seat != null ? seat.getChairNumber() : null,
                    qrPng != null,
                    ex.getMessage(),
                    ex
            );
            throw new IllegalStateException("Не удалось сформировать PDF билет", ex);
        }
    }

    private String buildHtml(Ticket ticket, byte[] qrPng) {
        var reservation = ticket.getReservation();
        var concert = reservation.getConcert();
        var seat = ticket.getSeat();

        String concertTitle = escape(concert.getTitle());
        String buyer = escape(defaultValue(reservation.getBuyerName(), "—"));
        var sessionStart = reservation.getSession() != null ? reservation.getSession().getStartsAt() : concert.getConcertDate();
        String dateTime = sessionStart != null
                ? DATE_TIME_FORMATTER.format(sessionStart)
                : "Уточняется";
        String venue = escape(defaultValue(concert.getVenue(), "—"));
        String price = formatPrice(centsToRubles(seat));
        String qrBase64 = Base64.getEncoder().encodeToString(qrPng);
        String ticketNo = ticket.getId().toString().substring(0, 8).toUpperCase(Locale.ROOT);
        String identifier = escape(defaultValue(ticket.getTicketToken(), ticketNo));
        boolean numberedSeat = concert.showsNumberedSeat(seat);
        String qrPlace = "";
        if (numberedSeat && seat != null) {
            if (concert.isTableSeating()) {
                qrPlace = """
                        <div class="qr-place">
                          <div class="place-label">СТОЛ</div>
                          <div class="value place-num">%d</div>
                        </div>
                        """.formatted(seat.getTableNumber());
            } else if (seat.getZoneName() != null && !seat.getZoneName().isBlank()) {
                int row = seat.getDisplayRowNumber() == null ? seat.getTableNumber() : seat.getDisplayRowNumber();
                qrPlace = """
                        <table class="qr-place"><tr>
                          <td><div class="place-label">ЗОНА</div><div class="value">%s</div></td>
                          <td><div class="place-label">РЯД</div><div class="value place-num">%d</div></td>
                          <td><div class="place-label">МЕСТО</div><div class="value place-num">%d</div></td>
                        </tr></table>
                        """.formatted(escape(seat.getZoneName()), row, seat.getChairNumber());
            } else if (seat.getDisplayRowNumber() != null) {
                qrPlace = """
                        <table class="qr-place"><tr>
                          <td><div class="place-label">РЯД</div><div class="value place-num">%d</div></td>
                          <td><div class="place-label">МЕСТО</div><div class="value place-num">%d</div></td>
                        </tr></table>
                        """.formatted(seat.getDisplayRowNumber(), seat.getChairNumber());
            } else {
                qrPlace = """
                        <table class="qr-place"><tr>
                          <td><div class="place-label">СТОЛ</div><div class="value place-num">%d</div></td>
                          <td><div class="place-label">МЕСТО</div><div class="value place-num">%d</div></td>
                        </tr></table>
                        """.formatted(seat.getTableNumber(), seat.getChairNumber());
            }
        }
        String pill = buildPill(seat, numberedSeat, price, identifier);
        String pageW = String.format(Locale.US, "%.2fpt", PAGE_WIDTH_PT);
        String pageH = String.format(Locale.US, "%.2fpt", PAGE_HEIGHT_PT);

        return """
                <!DOCTYPE html>
                <html lang="ru">
                <head>
                  <meta charset="UTF-8"/>
                  <style>
                    %s
                    @page {
                      size: %s %s;
                      margin: 0;
                    }
                    * { box-sizing: border-box; }
                    html, body {
                      margin: 0;
                      padding: 0;
                      font-family: 'TicketFont', sans-serif;
                      color: #111111;
                      background: #ffffff;
                    }
                    .sheet {
                      width: %s;
                      height: %s;
                      padding: 6pt;
                      page-break-inside: avoid;
                      overflow: hidden;
                    }
                    .sheet-back {
                      page-break-before: always;
                    }
                    .card {
                      border: 6pt solid %s;
                      border-radius: 16pt;
                      padding: 8pt 12pt 6pt 12pt;
                      height: 264pt;
                    }
                    .top { width: 100%%; border-collapse: collapse; }
                    .top td { vertical-align: top; padding: 0; }
                    .brand-logo { width: 108pt; height: 67pt; }
                    .title {
                      font-size: 15pt;
                      font-weight: bold;
                      line-height: 1.05;
                      margin: 2pt 8pt 0 0;
                      color: #111111;
                    }
                    .ticket-no {
                      font-size: 8.5pt;
                      color: #666666;
                      margin-top: 3pt;
                    }
                    .qr-cell { width: 150pt; text-align: center; vertical-align: top; }
                    .qr-cell img { width: 96pt; height: 96pt; }
                    .qr-place { width: 100%%; margin-top: 3pt; border-collapse: collapse; text-align: center; }
                    .qr-place td { width: 50%%; text-align: center; padding: 0 2pt; vertical-align: top; }
                    .place-label {
                      font-size: 6.2pt;
                      font-weight: bold;
                      letter-spacing: 0.3pt;
                      color: #8d8d8d;
                      line-height: 1.1;
                    }
                    .place-num { font-size: 14pt; line-height: 1.05; }
                    .qr-hint {
                      font-size: 6.2pt;
                      line-height: 1.2;
                      color: #444444;
                      margin-top: 1pt;
                    }
                    .meta {
                      width: 68%%;
                      border-collapse: collapse;
                      margin-top: -34pt;
                    }
                    .meta td { padding: 0 0 1.5pt 0; }
                    .label {
                      font-size: 6.6pt;
                      font-weight: bold;
                      letter-spacing: 1.15pt;
                      color: #8d8d8d;
                      line-height: 1.1;
                    }
                    .value {
                      font-size: 11pt;
                      font-weight: bold;
                      line-height: 1.15;
                      color: #111111;
                    }
                    .pill {
                      margin-top: 36pt;
                      background: %s;
                      border-radius: 12pt;
                      padding: 5pt 10pt 4pt 10pt;
                    }
                    .pill table { width: 100%%; border-collapse: collapse; }
                    .pill td { padding: 0 8pt 0 0; vertical-align: middle; white-space: nowrap; }
                    .pill td.token { padding-right: 0; }
                    .pk {
                      font-size: 6.4pt;
                      font-weight: bold;
                      letter-spacing: 0.45pt;
                      color: #111111;
                    }
                    .pv {
                      font-size: 10.5pt;
                      font-weight: bold;
                      color: #111111;
                    }
                    .pv-token { font-size: 6.8pt; letter-spacing: 0; white-space: nowrap; }
                    .rules-title {
                      font-size: 13pt;
                      font-weight: bold;
                      margin: 0 0 6pt 0;
                      letter-spacing: 0.4pt;
                    }
                    .rules-cols { width: 100%%; border-collapse: collapse; }
                    .rules-cols td {
                      width: 50%%;
                      vertical-align: top;
                      padding: 0 10pt 0 0;
                      font-size: 7.15pt;
                      line-height: 1.28;
                      color: #222222;
                    }
                    .rules-cols h3 {
                      font-size: 8pt;
                      font-weight: bold;
                      margin: 4pt 0 1pt 0;
                      color: #111111;
                    }
                    .rules-cols ul { margin: 0; padding-left: 11pt; }
                    .rules-cols li { margin: 0 0 1pt 0; }
                    .rules-footer {
                      margin: 6pt 0 0 0;
                      font-size: 7.4pt;
                      font-weight: bold;
                    }
                  </style>
                </head>
                <body>
                  <div class="sheet">
                    <div class="card">
                      <table class="top">
                        <tr>
                          <td>
                            <img class="brand-logo" src="%s" alt="App ticket"/>
                            <div class="title">%s</div>
                            <div class="ticket-no">Билет № %s</div>
                          </td>
                          <td class="qr-cell">
                            <img src="data:image/png;base64,%s" alt="QR"/>
                            %s
                            <div class="qr-hint">Покажите QR-код или распечатанный билет на входе</div>
                          </td>
                        </tr>
                      </table>
                      <table class="meta">
                        <tr><td><div class="label">КЛИЕНТ</div><div class="value">%s</div></td></tr>
                        <tr><td><div class="label">ДАТА И ВРЕМЯ</div><div class="value">%s</div></td></tr>
                        <tr><td><div class="label">ПЛОЩАДКА</div><div class="value">%s</div></td></tr>
                        <tr><td><div class="label">ОРГАНИЗАТОР</div><div class="value">%s</div></td></tr>
                      </table>
                      %s
                    </div>
                  </div>
                  <div class="sheet sheet-back">
                    <div class="card">
                      <div class="rules-title">Правила посещения мероприятия</div>
                      %s
                    </div>
                  </div>
                </body>
                </html>
                """.formatted(
                fontFaceCss(),
                pageW,
                pageH,
                pageW,
                pageH,
                LIME,
                LIME,
                logoSrc(),
                concertTitle,
                ticketNo,
                qrBase64,
                qrPlace,
                buyer,
                dateTime,
                venue,
                escape(organizerName(concert)),
                pill,
                SHORT_RULES
        );
    }

    private String buildPill(Seat seat, boolean numberedSeat, String price, String identifier) {
        String token = "<td class=\"token\"><span class=\"pk\">ИДЕНТИФИКАТОР</span> "
                + "<span class=\"pv pv-token\">" + identifier + "</span></td>";
        String priceCell = "<td><span class=\"pk\">СТОИМОСТЬ</span> <span class=\"pv\">" + price + "</span></td>";
        String cells;
        if (!numberedSeat && seat != null && seat.getCategory() != null) {
            cells = "<td><span class=\"pk\">КАТЕГОРИЯ</span> <span class=\"pv\">"
                    + escape(seat.getCategory().getName()) + "</span></td>" + priceCell + token;
        } else {
            cells = priceCell + token;
        }
        return "<div class=\"pill\"><table><tr>" + cells + "</tr></table></div>";
    }

    private String organizerName(com.surnekev.ticketing.domain.Concert concert) {
        try {
            if (concert.getOrganizer() != null
                    && concert.getOrganizer().getName() != null
                    && !concert.getOrganizer().getName().isBlank()) {
                return concert.getOrganizer().getName();
            }
        } catch (RuntimeException ex) {
            log.warn("Organizer name is not available for concert {}: {}", concert.getId(), ex.getMessage());
        }
        return "—";
    }

    private double centsToRubles(Seat seat) {
        if (seat == null) {
            return 0;
        }
        Integer override = seat.getPriceOverrideCents();
        if (override != null) {
            return override / 100.0;
        }
        if (seat.getCategory() != null) {
            return seat.getCategory().getPriceCents() / 100.0;
        }
        return 0;
    }

    private String escape(String value) {
        return HtmlUtils.htmlEscapeDecimal(value != null ? value : "");
    }

    private String defaultValue(String value, String fallback) {
        return value != null && !value.isBlank() ? value : fallback;
    }

    private String formatPrice(double rubles) {
        DecimalFormatSymbols symbols = DecimalFormatSymbols.getInstance(Locale.forLanguageTag("ru-RU"));
        symbols.setGroupingSeparator('\u00a0');
        symbols.setDecimalSeparator(',');
        DecimalFormat format = new DecimalFormat("#,##0.00", symbols);
        return escape(format.format(rubles)) + "\u00a0&#8381;";
    }

    private String fontFaceCss() {
        if (cachedFontFaceCss != null) {
            return cachedFontFaceCss;
        }
        byte[] regular = readResource("/fonts/DejaVuSans.ttf");
        byte[] bold = readResource("/fonts/DejaVuSans-Bold.ttf");
        if (regular != null) {
            if (bold == null) {
                bold = regular;
            }
            log.info("Embedding bundled DejaVu fonts for ticket PDF");
        }
        for (FontFiles candidate : FONT_CANDIDATES) {
            if (regular != null) {
                break;
            }
            Path regularPath = Path.of(candidate.regular());
            Path boldPath = Path.of(candidate.bold());
            if (!Files.exists(regularPath)) {
                continue;
            }
            try {
                regular = Files.readAllBytes(regularPath);
                bold = Files.exists(boldPath) ? Files.readAllBytes(boldPath) : regular;
                log.info("Embedding PDF fonts from {} and {}", candidate.regular(), candidate.bold());
                break;
            } catch (IOException e) {
                log.warn("Unable to read font {}: {}", candidate.regular(), e.getMessage());
            }
        }
        if (regular == null) {
            if (!fontWarningLogged) {
                log.warn("Cyrillic-capable font not found. PDF may show placeholders for Russian text.");
                fontWarningLogged = true;
            }
            cachedFontFaceCss = "";
            return cachedFontFaceCss;
        }
        if (bold == null) {
            bold = regular;
        }
        cachedFontFaceCss = """
                @font-face {
                  font-family: 'TicketFont';
                  src: url('data:font/ttf;base64,%s') format('truetype');
                  font-weight: 400;
                  font-style: normal;
                }
                @font-face {
                  font-family: 'TicketFont';
                  src: url('data:font/ttf;base64,%s') format('truetype');
                  font-weight: 700;
                  font-style: normal;
                }
                """.formatted(
                Base64.getEncoder().encodeToString(regular),
                Base64.getEncoder().encodeToString(bold)
        );
        return cachedFontFaceCss;
    }

    private String logoSrc() {
        if (cachedLogoSrc != null) {
            return cachedLogoSrc;
        }
        byte[] bytes = readResource("/ticket/logo.png");
        if (bytes == null) {
            cachedLogoSrc = "";
            return cachedLogoSrc;
        }
        cachedLogoSrc = "data:image/png;base64," + Base64.getEncoder().encodeToString(bytes);
        return cachedLogoSrc;
    }

    private byte[] readResource(String name) {
        try (var resource = TicketPdfService.class.getResourceAsStream(name)) {
            if (resource == null) {
                return null;
            }
            return resource.readAllBytes();
        } catch (IOException e) {
            log.warn("Unable to read font resource {}: {}", name, e.getMessage());
            return null;
        }
    }
}
