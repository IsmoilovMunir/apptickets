package com.surnekev.ticketing.service.scheme;

import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;
import org.xml.sax.InputSource;

import javax.xml.parsers.DocumentBuilderFactory;
import java.io.StringReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SchemeLibraryImportTest {

    private final SvgSanitizer sanitizer = new SvgSanitizer();
    private final SchemeMarkupAnalyzer analyzer = new SchemeMarkupAnalyzer();

    private static Path projectFile(String relative) {
        Path fromBackend = Path.of("..").resolve(relative);
        if (Files.exists(fromBackend)) {
            return fromBackend;
        }
        return Path.of(relative);
    }

    private static Document parseXml(String svg) throws Exception {
        return DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(new InputSource(new StringReader(svg)));
    }

    @Test
    void hallSchemeIsPublishableAndMalformedAttributeIsRepaired() throws Exception {
        String source = Files.readString(projectFile("frontend/src/assets/hall.svg"));
        SvgSanitizer.Result result = sanitizer.sanitize(source);
        parseXml(result.svg());

        assertTrue(result.svg().contains("data-table=\"31\""));
        assertFalse(result.svg().contains("\"31\" data-table"));
        assertTrue(result.warnings().stream().anyMatch(message -> message.contains("без имени атрибута")));

        SchemeMarkupAnalyzer.Report report = analyzer.analyze(result.svg(), result.warnings());
        assertTrue(report.publishable(), () -> report.errors().toString());
        assertEquals(50, report.tablesCount());
        assertEquals(500, report.seatsCount());
        assertTrue(report.tables().stream().allMatch(table -> table.chairsCount() == 10));
    }

    @Test
    void hall2ReportsDuplicateSeatIds() throws Exception {
        String source = Files.readString(projectFile("frontend/src/assets/hall2.svg"));
        SvgSanitizer.Result result = sanitizer.sanitize(source);
        parseXml(result.svg());

        SchemeMarkupAnalyzer.Report report = analyzer.analyze(result.svg(), result.warnings());
        assertEquals(50, report.tablesCount());
        assertEquals(500, report.seatsCount());
        String duplicates = report.warnings().stream()
                .filter(issue -> issue.code().equals("DUPLICATE_SEAT_ID"))
                .map(SchemeMarkupAnalyzer.Issue::message)
                .findFirst()
                .orElse("");
        assertTrue(duplicates.contains("101, 102, 103, 104, 105, 106, 107, 108, 109, 110"), duplicates);
    }

    @Test
    void removesScriptsEventHandlersAndExternalReferences() throws Exception {
        String source = """
                <?xml version="1.0"?>
                <!DOCTYPE svg [<!ENTITY xxe SYSTEM "file:///etc/passwd">]>
                <svg xmlns="http://www.w3.org/2000/svg" xmlns:xlink="http://www.w3.org/1999/xlink" onload="alert(1)">
                  <script>alert(1)</script>
                  <foreignObject><div xmlns="http://www.w3.org/1999/xhtml">x</div></foreignObject>
                  <circle cx="10" cy="10" r="5" fill="#E14C4C" data-table="1" onclick="alert(2)"/>
                  <circle cx="20" cy="10" r="2" data-seat-id="101"/>
                  <a xlink:href="javascript:alert(3)"><circle cx="1" cy="1" r="1"/></a>
                  <image href="https://example.com/a.png"/>
                  <use href="#shape"/>
                  <text>Стол &amp; стул</text>
                </svg>
                """;
        SvgSanitizer.Result result = sanitizer.sanitize(source);
        parseXml(result.svg());
        String svg = result.svg().toLowerCase();

        assertFalse(svg.contains("<script"));
        assertFalse(svg.contains("foreignobject"));
        assertFalse(svg.contains("onload"));
        assertFalse(svg.contains("onclick"));
        assertFalse(svg.contains("javascript:"));
        assertFalse(svg.contains("example.com"));
        assertFalse(svg.contains("<!doctype"));
        assertTrue(result.svg().contains("href=\"#shape\""));
        assertTrue(result.svg().contains("data-seat-id=\"101\""));
        assertTrue(result.svg().contains("Стол &amp; стул"));

        SchemeMarkupAnalyzer.Report report = analyzer.analyze(result.svg(), result.warnings());
        assertTrue(report.publishable(), () -> report.errors().toString());
        assertEquals(1, report.seatsCount());
    }

    @Test
    void duplicateSeatPositionBlocksPublication() {
        String svg = """
                <svg xmlns="http://www.w3.org/2000/svg">
                  <circle data-table="3"/>
                  <circle data-seat-id="301"/>
                  <circle data-seat-id="301"/>
                  <circle data-table="4"/>
                  <circle data-table="4"/>
                </svg>
                """;
        SvgSanitizer.Result result = sanitizer.sanitize(svg);
        SchemeMarkupAnalyzer.Report report = analyzer.analyze(result.svg(), List.of());
        assertFalse(report.publishable());
        assertTrue(report.errors().stream().anyMatch(issue -> issue.code().equals("DUPLICATE_SEAT")));
        assertTrue(report.errors().stream().anyMatch(issue -> issue.code().equals("DUPLICATE_TABLE")));
    }

    @Test
    void schemeWithoutMarkupCannotBePublished() {
        SvgSanitizer.Result result = sanitizer.sanitize("""
                <svg xmlns="http://www.w3.org/2000/svg"><circle cx="1" cy="1" r="1"/></svg>
                """);
        SchemeMarkupAnalyzer.Report report = analyzer.analyze(result.svg(), result.warnings());
        assertFalse(report.publishable());
        assertTrue(report.errors().stream().anyMatch(issue -> issue.code().equals("NO_SEATS")));
        assertEquals(1, report.unmarkedCircles());
    }

    @Test
    void rejectsFileThatIsNotSvg() {
        try {
            sanitizer.sanitize("<html><body>hello</body></html>");
        } catch (IllegalArgumentException ex) {
            assertTrue(ex.getMessage().contains("SVG"));
            return;
        }
        throw new AssertionError("Файл без SVG должен быть отклонён");
    }
}
