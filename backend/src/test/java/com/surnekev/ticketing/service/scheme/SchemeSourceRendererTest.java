package com.surnekev.ticketing.service.scheme;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SchemeSourceRendererTest {

    private final SvgSanitizer sanitizer = new SvgSanitizer();
    private final SchemeMarkupAnalyzer analyzer = new SchemeMarkupAnalyzer();
    private final SchemeSourceRenderer renderer = new SchemeSourceRenderer(new ObjectMapper(), sanitizer);

    @Test
    void editorSourceExportsTablesChairsRowsAndDanceFloor() {
        String source = """
                {
                  "version": 1,
                  "mode": "editor",
                  "width": 3569,
                  "height": 2200,
                  "objects": [
                    {
                      "id": "t1", "type": "table", "x": 100, "y": 100, "width": 121, "height": 121,
                      "rotation": 0, "fill": "#E14C4C", "stroke": "none", "strokeWidth": 2, "opacity": 1,
                      "tableNumber": 1, "shape": "circle", "chairRadius": 19, "chairFill": "#505050", "showNumber": true,
                      "chairs": [
                        {"number": 1, "dx": 0, "dy": -94},
                        {"number": 2, "dx": 94, "dy": 0}
                      ]
                    },
                    {
                      "id": "s1", "type": "seat", "x": 500, "y": 500, "width": 38, "height": 38,
                      "rotation": 0, "fill": "#505050", "stroke": "none", "strokeWidth": 2, "opacity": 1,
                      "shape": "circle", "rowNumber": 2, "seatNumber": 1, "showNumber": true
                    },
                    {
                      "id": "s2", "type": "seat", "x": 550, "y": 500, "width": 38, "height": 38,
                      "rotation": 0, "fill": "#505050", "stroke": "none", "strokeWidth": 2, "opacity": 1,
                      "shape": "circle", "rowNumber": 2, "seatNumber": 2, "showNumber": true
                    },
                    {
                      "id": "d1", "type": "dancefloor", "x": 1000, "y": 800, "width": 300, "height": 300,
                      "rotation": 0, "fill": "#E46904", "stroke": "none", "strokeWidth": 2, "opacity": 1,
                      "shape": "circle", "capacity": 250, "label": "Танцпол"
                    }
                  ]
                }
                """;

        SchemeSourceRenderer.Rendered rendered = renderer.render(source);
        String svg = rendered.svg();
        assertTrue(svg.contains("viewBox=\"0 0 3569 2200\""));
        assertTrue(svg.contains("data-table=\"1\""));
        assertTrue(svg.contains("data-seat-id=\"101\" data-table=\"1\" data-chair=\"1\""), svg);
        assertTrue(svg.contains("data-seat-id=\"102\" data-table=\"1\" data-chair=\"2\""), svg);
        assertTrue(svg.contains("data-seat-id=\"201\" data-table=\"2\" data-chair=\"1\""), svg);
        assertTrue(svg.contains("data-dance-floor-capacity=\"250\""), svg);
        assertTrue(svg.contains("<circle"), svg);
        assertTrue(rendered.extraIssues().isEmpty(), () -> rendered.extraIssues().toString());

        SchemeMarkupAnalyzer.Report report = analyzer.analyze(svg, sanitizer.sanitize(svg).warnings());
        assertTrue(report.publishable(), () -> report.errors().toString());
        assertEquals(2, report.tablesCount());
        assertEquals(4, report.seatsCount());
        assertTrue(report.hasDanceFloor());
        assertEquals(250, report.danceFloorCapacity());
    }

    @Test
    void editorReportsMissingDanceFloorCapacityAndDuplicateTables() {
        String source = """
                {
                  "mode": "editor", "width": 1000, "height": 1000,
                  "objects": [
                    {"id": "a", "type": "table", "x": 10, "y": 10, "width": 100, "height": 100, "tableNumber": 3,
                     "chairs": [{"number": 1, "dx": 0, "dy": -80}]},
                    {"id": "b", "type": "table", "x": 300, "y": 10, "width": 100, "height": 100, "tableNumber": 3,
                     "chairs": [{"number": 1, "dx": 0, "dy": -80}]},
                    {"id": "d", "type": "dancefloor", "x": 500, "y": 500, "width": 200, "height": 120,
                     "shape": "rect", "capacity": 0}
                  ]
                }
                """;
        SchemeSourceRenderer.Rendered rendered = renderer.render(source);
        SchemeMarkupAnalyzer.Report report = analyzer.analyze(rendered.svg(), null);
        assertTrue(report.errors().stream().anyMatch(issue -> issue.code().equals("DUPLICATE_TABLE")));
        assertTrue(report.errors().stream()
                .filter(issue -> issue.code().equals("DUPLICATE_TABLE"))
                .flatMap(issue -> issue.targets().stream())
                .anyMatch(target -> target.startsWith("element:")));
        assertTrue(rendered.extraIssues().stream()
                .anyMatch(issue -> issue.code().equals("DANCE_FLOOR_CAPACITY_REQUIRED")
                        && issue.targets().contains("object:d")));
    }

    @Test
    void importAssignmentsMarkElementsAndKeepGraphics() {
        String svg = """
                <svg xmlns="http://www.w3.org/2000/svg" width="400" height="300" viewBox="0 0 400 300">
                  <rect x="0" y="0" width="400" height="300" fill="#ffffff"/>
                  <circle cx="100" cy="100" r="40" fill="#E14C4C"/>
                  <circle cx="160" cy="100" r="12" fill="#505050"/>
                  <circle cx="40" cy="100" r="12" fill="#505050"/>
                </svg>
                """;
        String source = """
                {
                  "version": 1,
                  "mode": "import",
                  "svg": %s,
                  "assignments": {
                    "2": {"kind": "table", "table": 5},
                    "3": {"kind": "seat", "table": 5, "chair": 1},
                    "4": {"kind": "seat", "table": 5, "chair": 2}
                  }
                }
                """.formatted(new ObjectMapper().valueToTree(svg).toString());

        SchemeSourceRenderer.Rendered rendered = renderer.render(source);
        assertEquals("import", rendered.mode());
        assertTrue(rendered.svg().contains("fill=\"#E14C4C\""));
        assertTrue(rendered.svg().contains("data-table=\"5\""));
        assertTrue(rendered.svg().contains("data-seat-id=\"501\""), rendered.svg());
        assertTrue(rendered.svg().contains("data-seat-id=\"502\""), rendered.svg());

        SchemeMarkupAnalyzer.Report report = analyzer.analyze(rendered.svg(), null);
        assertTrue(report.publishable(), () -> report.errors().toString());
        assertEquals(1, report.tablesCount());
        assertEquals(2, report.seatsCount());
        assertFalse(rendered.sourceJson().contains("data-seat-id=\\\"501\\\""));
    }

    @Test
    void decorationAssignmentRemovesExistingMarkup() {
        String svg = "<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"200\" height=\"200\">"
                + "<circle cx=\"20\" cy=\"20\" r=\"10\" fill=\"#E14C4C\" data-table=\"1\"/>"
                + "<circle cx=\"50\" cy=\"20\" r=\"5\" data-seat-id=\"101\" data-table=\"1\" data-chair=\"1\"/>"
                + "</svg>";
        String source = "{\"mode\":\"import\",\"svg\":" + new ObjectMapper().valueToTree(svg)
                + ",\"assignments\":{\"1\":{\"kind\":\"decoration\"}}}";
        SchemeSourceRenderer.Rendered rendered = renderer.render(source);
        assertTrue(rendered.svg().contains("<circle cx=\"20\" cy=\"20\" fill=\"#E14C4C\" r=\"10\"/>"), rendered.svg());
        assertTrue(rendered.svg().contains("data-seat-id=\"101\""));
    }
}
