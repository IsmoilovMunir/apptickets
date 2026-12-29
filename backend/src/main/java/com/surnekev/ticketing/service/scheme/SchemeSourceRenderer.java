package com.surnekev.ticketing.service.scheme;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.stereotype.Component;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import java.io.StringReader;
import java.io.StringWriter;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Формирует SVG из исходника редактора или из импортированного SVG с назначенной разметкой.
 */
@Component
public class SchemeSourceRenderer {

    public static final int MAX_SOURCE_CHARS = 15 * 1024 * 1024;
    private static final int MAX_OBJECTS = 5000;
    private static final int MAX_BACKGROUND_CHARS = 8 * 1024 * 1024;

    private static final Pattern COLOR = Pattern.compile(
            "^(#[0-9a-fA-F]{3,8}|none|transparent|[a-zA-Z]{1,30}|rgba?\\([0-9.,%\\s]+\\))$");
    private static final Pattern ID = Pattern.compile("^[A-Za-z0-9_-]{1,64}$");
    private static final Pattern DATA_IMAGE = Pattern.compile(
            "^data:image/(png|jpeg|webp);base64,([A-Za-z0-9+/=\\r\\n]+)$");

    private static final Set<String> MARKUP_ATTRIBUTES = Set.of(
            "data-table", "data-chair", "data-seat-id", "data-dance-floor-capacity");

    private final ObjectMapper objectMapper;
    private final SvgSanitizer sanitizer;

    public SchemeSourceRenderer(ObjectMapper objectMapper, SvgSanitizer sanitizer) {
        this.objectMapper = objectMapper;
        this.sanitizer = sanitizer;
    }

    public record Rendered(String sourceJson, String svg, String mode, List<SchemeMarkupAnalyzer.Issue> extraIssues) {
    }

    public JsonNode parse(String sourceJson) {
        if (sourceJson == null || sourceJson.isBlank()) {
            throw new IllegalArgumentException("Исходник схемы пустой");
        }
        if (sourceJson.length() > MAX_SOURCE_CHARS) {
            throw new IllegalArgumentException("Исходник схемы слишком большой");
        }
        try {
            JsonNode node = objectMapper.readTree(sourceJson);
            if (node == null || !node.isObject()) {
                throw new IllegalArgumentException("Исходник схемы должен быть объектом JSON");
            }
            return node;
        } catch (IllegalArgumentException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new IllegalArgumentException("Исходник схемы содержит некорректный JSON");
        }
    }

    public String initialEditorSource() {
        ObjectNode root = objectMapper.createObjectNode();
        root.put("version", 1);
        root.put("mode", "editor");
        root.put("width", 3569);
        root.put("height", 2200);
        root.putArray("objects");
        return root.toString();
    }

    public String initialImportSource(String svg) {
        ObjectNode root = objectMapper.createObjectNode();
        root.put("version", 1);
        root.put("mode", "import");
        root.put("svg", svg);
        root.putObject("assignments");
        return root.toString();
    }

    public Rendered render(String sourceJson) {
        JsonNode root = parse(sourceJson);
        String mode = root.path("mode").asText("editor");
        if ("import".equals(mode)) {
            return renderImport(root);
        }
        if (!"editor".equals(mode)) {
            throw new IllegalArgumentException("Неизвестный режим исходника схемы");
        }
        return renderEditor(root);
    }

    private Rendered renderImport(JsonNode root) {
        String original = root.path("svg").asText("");
        if (original.isBlank()) {
            throw new IllegalArgumentException("В исходнике импортированной схемы нет SVG");
        }
        SvgSanitizer.Result sanitized = sanitizer.sanitize(original);
        Document document = parseXml(sanitized.svg());
        List<Element> elements = new ArrayList<>();
        collect(document.getDocumentElement(), elements);

        JsonNode assignments = root.path("assignments");
        if (!assignments.isMissingNode() && !assignments.isObject()) {
            throw new IllegalArgumentException("Разметка импортированной схемы задана неверно");
        }
        if (assignments.isObject()) {
            Iterator<Map.Entry<String, JsonNode>> fields = assignments.fields();
            while (fields.hasNext()) {
                Map.Entry<String, JsonNode> entry = fields.next();
                int index;
                try {
                    index = Integer.parseInt(entry.getKey());
                } catch (NumberFormatException ex) {
                    throw new IllegalArgumentException("Некорректный номер элемента разметки");
                }
                if (index < 0 || index >= elements.size()) {
                    throw new IllegalArgumentException("Элемент разметки №" + index + " отсутствует в SVG");
                }
                Element element = elements.get(index);
                for (String attribute : MARKUP_ATTRIBUTES) {
                    element.removeAttribute(attribute);
                }
                JsonNode assignment = entry.getValue();
                String kind = assignment.path("kind").asText("");
                switch (kind) {
                    case "table" -> element.setAttribute("data-table", String.valueOf(integer(assignment, "table", 0)));
                    case "seat" -> {
                        int table = integer(assignment, "table", 0);
                        int chair = integer(assignment, "chair", 0);
                        element.setAttribute("data-table", String.valueOf(table));
                        element.setAttribute("data-chair", String.valueOf(chair));
                        element.setAttribute("data-seat-id", String.valueOf(table * 100 + chair));
                    }
                    case "dancefloor" -> {
                        element.setAttribute("data-table", "0");
                        int capacity = integer(assignment, "capacity", 0);
                        if (capacity > 0) {
                            element.setAttribute("data-dance-floor-capacity", String.valueOf(capacity));
                        }
                        if (localName(element).equals("circle")) {
                            element.setAttribute("fill", "#E46904");
                        }
                    }
                    case "decoration" -> {
                        // Атрибуты разметки уже удалены.
                    }
                    default -> throw new IllegalArgumentException("Неизвестный тип разметки: " + kind);
                }
            }
        }

        String svg = serialize(document);
        SvgSanitizer.Result checked = sanitizer.sanitize(svg);

        ObjectNode stored = ((ObjectNode) root).deepCopy();
        stored.put("version", 1);
        stored.put("mode", "import");
        stored.put("svg", sanitized.svg());
        if (!stored.has("assignments")) {
            stored.putObject("assignments");
        }
        return new Rendered(stored.toString(), checked.svg(), "import", List.of());
    }

    private Rendered renderEditor(JsonNode root) {
        double width = dimension(root, "width", 3569);
        double height = dimension(root, "height", 2200);
        JsonNode objects = root.path("objects");
        if (!objects.isArray()) {
            throw new IllegalArgumentException("В исходнике схемы нет списка объектов");
        }
        if (objects.size() > MAX_OBJECTS) {
            throw new IllegalArgumentException("На схеме больше " + MAX_OBJECTS + " объектов");
        }

        List<SchemeMarkupAnalyzer.Issue> extra = new ArrayList<>();
        StringBuilder svg = new StringBuilder();
        svg.append("<svg xmlns=\"http://www.w3.org/2000/svg\" xmlns:xlink=\"http://www.w3.org/1999/xlink\" width=\"")
                .append(num(width)).append("\" height=\"").append(num(height))
                .append("\" viewBox=\"0 0 ").append(num(width)).append(' ').append(num(height)).append("\">\n");
        svg.append("<rect x=\"0\" y=\"0\" width=\"").append(num(width)).append("\" height=\"").append(num(height))
                .append("\" fill=\"#ffffff\"/>\n");

        JsonNode background = root.path("background");
        if (background.isObject() && background.path("export").asBoolean(false)) {
            String dataUrl = background.path("dataUrl").asText("");
            if (!dataUrl.isBlank()) {
                validateImage(dataUrl);
                double opacity = clamp(background.path("opacity").asDouble(1), 0, 1);
                svg.append("<image x=\"0\" y=\"0\" width=\"").append(num(width)).append("\" height=\"")
                        .append(num(height)).append("\" preserveAspectRatio=\"none\" opacity=\"").append(num(opacity))
                        .append("\" href=\"").append(dataUrl.replaceAll("\\s", "")).append("\"/>\n");
            }
        } else if (background.isObject() && !background.path("dataUrl").asText("").isBlank()) {
            validateImage(background.path("dataUrl").asText());
        }

        Set<String> ids = new HashSet<>();
        List<JsonNode> seatsByRow = new ArrayList<>();
        int danceFloors = 0;
        List<JsonNode> zones = new ArrayList<>();
        Map<String, Integer> zoneNumbers = new java.util.IdentityHashMap<>();
        Set<Integer> usedZoneNumbers = new HashSet<>();
        for (JsonNode object : objects) {
            if ("zone".equals(object.path("type").asText(""))) {
                zones.add(object);
                int zoneNumber = integer(object, "zoneNumber", 0);
                if (zoneNumber > 0) {
                    usedZoneNumbers.add(zoneNumber);
                }
            }
        }
        int nextZoneNumber = 1;
        for (JsonNode zone : zones) {
            int zoneNumber = integer(zone, "zoneNumber", 0);
            if (zoneNumber < 1 || zoneNumbers.containsValue(zoneNumber)) {
                while (usedZoneNumbers.contains(nextZoneNumber)) {
                    nextZoneNumber++;
                }
                zoneNumber = nextZoneNumber;
                usedZoneNumbers.add(zoneNumber);
            }
            zoneNumbers.put(zone.path("id").asText(), zoneNumber);
            appendZone(svg, zone, zoneNumber, extra);
        }

        for (JsonNode object : objects) {
            String type = object.path("type").asText("");
            String id = object.path("id").asText("");
            if (!ID.matcher(id).matches()) {
                throw new IllegalArgumentException("У объекта схемы некорректный идентификатор");
            }
            if (!ids.add(id)) {
                throw new IllegalArgumentException("Идентификатор объекта повторяется: " + id);
            }
            String target = "object:" + id;
            double x = coordinate(object, "x");
            double y = coordinate(object, "y");
            double w = Math.max(0, number(object, "width", 0));
            double h = Math.max(0, number(object, "height", 0));
            double rotation = number(object, "rotation", 0);
            String transform = rotation == 0 ? "" : " transform=\"rotate(" + num(rotation) + " " + num(x + w / 2) + " " + num(y + h / 2) + ")\"";
            String style = paint(object);

            if (outside(x, y, w, h, width, height) && !"line".equals(type)) {
                extra.add(new SchemeMarkupAnalyzer.Issue("warning", "OUTSIDE_CANVAS",
                        "Объект выходит за границы холста", List.of(target)));
            }

            switch (type) {
                case "rect" -> {
                    double rx = Math.max(0, number(object, "radius", 0));
                    svg.append("<rect data-object-id=\"").append(id).append("\" x=\"").append(num(x)).append("\" y=\"")
                            .append(num(y)).append("\" width=\"").append(num(w)).append("\" height=\"").append(num(h))
                            .append("\" rx=\"").append(num(rx)).append('"').append(style).append(transform).append("/>\n");
                }
                case "ellipse" -> svg.append("<ellipse data-object-id=\"").append(id).append("\" cx=\"").append(num(x + w / 2))
                        .append("\" cy=\"").append(num(y + h / 2)).append("\" rx=\"").append(num(w / 2))
                        .append("\" ry=\"").append(num(h / 2)).append('"').append(style).append(transform).append("/>\n");
                case "line" -> {
                    double x2 = coordinate(object, "x2");
                    double y2 = coordinate(object, "y2");
                    String stroke = color(object, "stroke", "#333333");
                    if ("none".equals(stroke)) {
                        stroke = "#333333";
                    }
                    double strokeWidth = Math.max(0.5, number(object, "strokeWidth", 4));
                    svg.append("<line data-object-id=\"").append(id).append("\" x1=\"").append(num(x)).append("\" y1=\"")
                            .append(num(y)).append("\" x2=\"").append(num(x2)).append("\" y2=\"").append(num(y2))
                            .append("\" stroke=\"").append(stroke).append("\" stroke-width=\"").append(num(strokeWidth))
                            .append("\"/>\n");
                }
                case "text" -> {
                    double fontSize = Math.max(1, number(object, "fontSize", 48));
                    String fill = color(object, "fill", "#222222");
                    svg.append("<text data-object-id=\"").append(id).append("\" x=\"").append(num(x + w / 2))
                            .append("\" y=\"").append(num(y + h / 2)).append("\" font-size=\"").append(num(fontSize))
                            .append("\" font-family=\"Arial, sans-serif\" text-anchor=\"middle\" dominant-baseline=\"central\" fill=\"")
                            .append(fill).append('"').append(transform).append('>')
                            .append(escape(object.path("text").asText(""))).append("</text>\n");
                }
                case "table" -> appendTable(svg, object, id, x, y, w, h, rotation, style, extra, target,
                        zoneFor(zones, zoneNumbers, x + w / 2, y + h / 2));
                case "seat" -> seatsByRow.add(object);
                case "zone" -> {
                    if (object.path("zoneName").asText("").isBlank()) {
                        extra.add(new SchemeMarkupAnalyzer.Issue("error", "ZONE_NAME_REQUIRED",
                                "У зоны укажите название, например «Партер» или «VIP зона»", List.of(target)));
                    }
                }
                case "dancefloor" -> {
                    danceFloors++;
                    int capacity = integer(object, "capacity", 0);
                    String shape = object.path("shape").asText("ellipse");
                    String capacityAttr = capacity > 0 ? " data-dance-floor-capacity=\"" + capacity + "\"" : "";
                    if ("rect".equals(shape)) {
                        svg.append("<rect data-object-id=\"").append(id).append("\" x=\"").append(num(x)).append("\" y=\"")
                                .append(num(y)).append("\" width=\"").append(num(w)).append("\" height=\"").append(num(h))
                                .append("\" rx=\"").append(num(Math.max(0, number(object, "radius", 0))))
                                .append("\" fill=\"#E46904\" data-table=\"0\"").append(capacityAttr).append(transform).append("/>\n");
                    } else if (Math.abs(w - h) < 0.5) {
                        svg.append("<circle data-object-id=\"").append(id).append("\" cx=\"").append(num(x + w / 2))
                                .append("\" cy=\"").append(num(y + h / 2)).append("\" r=\"").append(num(w / 2))
                                .append("\" fill=\"#E46904\" data-table=\"0\"").append(capacityAttr)
                                .append(" class=\"dance-floor\"").append(transform).append("/>\n");
                    } else {
                        svg.append("<ellipse data-object-id=\"").append(id).append("\" cx=\"").append(num(x + w / 2))
                                .append("\" cy=\"").append(num(y + h / 2)).append("\" rx=\"").append(num(w / 2))
                                .append("\" ry=\"").append(num(h / 2))
                                .append("\" fill=\"#E46904\" data-table=\"0\"").append(capacityAttr)
                                .append(" class=\"dance-floor\"").append(transform).append("/>\n");
                    }
                    String label = object.path("label").asText("Танцпол");
                    if (!label.isBlank()) {
                        double fontSize = Math.max(12, Math.min(w, h) / 5);
                        svg.append("<text x=\"").append(num(x + w / 2)).append("\" y=\"").append(num(y + h / 2))
                                .append("\" font-size=\"").append(num(fontSize))
                                .append("\" font-family=\"Arial, sans-serif\" text-anchor=\"middle\" dominant-baseline=\"central\" fill=\"#ffffff\" pointer-events=\"none\"")
                                .append(transform).append('>').append(escape(label)).append("</text>\n");
                    }
                    if (capacity <= 0) {
                        extra.add(new SchemeMarkupAnalyzer.Issue("error", "DANCE_FLOOR_CAPACITY_REQUIRED",
                                "У танцпола укажите вместимость больше нуля", List.of(target)));
                    }
                }
                default -> throw new IllegalArgumentException("Неизвестный тип объекта схемы: " + type);
            }
        }

        appendRowSeats(svg, seatsByRow, extra, zones, zoneNumbers);

        if (danceFloors > 1) {
            List<String> targets = new ArrayList<>();
            for (JsonNode object : objects) {
                if ("dancefloor".equals(object.path("type").asText())) {
                    targets.add("object:" + object.path("id").asText());
                }
            }
            extra.add(new SchemeMarkupAnalyzer.Issue("error", "MULTIPLE_DANCE_FLOORS_ERROR",
                    "На схеме больше одного танцпола: " + danceFloors, targets));
        }

        for (JsonNode object : objects) {
            String type = object.path("type").asText("");
            if (("ellipse".equals(type) || "rect".equals(type))
                    && "#e46904".equals(object.path("fill").asText("").trim().toLowerCase(Locale.ROOT))
                    && "ellipse".equals(type)) {
                extra.add(new SchemeMarkupAnalyzer.Issue("error", "DECORATION_DANCE_FLOOR_COLOR",
                        "Декоративный круг имеет цвет танцпола #E46904, и карта зала примет его за танцпол",
                        List.of("object:" + object.path("id").asText())));
            }
        }

        svg.append("</svg>\n");
        SvgSanitizer.Result checked = sanitizer.sanitize(svg.toString());

        ObjectNode stored = ((ObjectNode) root).deepCopy();
        stored.put("version", 1);
        stored.put("mode", "editor");
        stored.put("width", width);
        stored.put("height", height);
        return new Rendered(stored.toString(), checked.svg(), "editor", extra);
    }

    private record ZoneRef(String name, int number) {
    }

    private static void appendZone(StringBuilder svg, JsonNode zone, int zoneNumber, List<SchemeMarkupAnalyzer.Issue> extra) {
        String id = zone.path("id").asText();
        double x = coordinate(zone, "x");
        double y = coordinate(zone, "y");
        double w = Math.max(0, number(zone, "width", 0));
        double h = Math.max(0, number(zone, "height", 0));
        double rotation = number(zone, "rotation", 0);
        String transform = rotation == 0 ? "" : " transform=\"rotate(" + num(rotation) + " " + num(x + w / 2) + " " + num(y + h / 2) + ")\"";
        String name = zone.path("zoneName").asText("").trim();
        String fill = color(zone, "fill", "#E7F1FF");
        String stroke = color(zone, "stroke", "#6EA8FE");
        double opacity = clamp(number(zone, "opacity", 0.85), 0, 1);
        double strokeWidth = Math.max(0, number(zone, "strokeWidth", 3));
        svg.append("<g data-object-id=\"").append(id).append("\" class=\"scheme-zone\" data-zone-name=\"")
                .append(escape(name)).append("\" data-zone-number=\"").append(zoneNumber).append('"').append(transform).append(">\n");
        svg.append("<rect x=\"").append(num(x)).append("\" y=\"").append(num(y)).append("\" width=\"").append(num(w))
                .append("\" height=\"").append(num(h)).append("\" rx=\"").append(num(Math.max(0, number(zone, "radius", 24))))
                .append("\" fill=\"").append(fill).append("\" stroke=\"").append(stroke)
                .append("\" stroke-width=\"").append(num(strokeWidth)).append("\" opacity=\"").append(num(opacity)).append("\"/>\n");
        double fontSize = Math.max(12, number(zone, "fontSize", 40));
        svg.append("<text x=\"").append(num(x + w / 2)).append("\" y=\"").append(num(y + 36))
                .append("\" font-size=\"").append(num(fontSize))
                .append("\" font-family=\"Arial, sans-serif\" font-weight=\"bold\" text-anchor=\"middle\" dominant-baseline=\"central\" fill=\"")
                .append("none".equals(stroke) ? "#333333" : stroke).append("\" pointer-events=\"none\">")
                .append(escape(name)).append("</text>\n");
        svg.append("</g>\n");
    }

    private static boolean zoneContains(JsonNode zone, double px, double py) {
        double x = coordinate(zone, "x");
        double y = coordinate(zone, "y");
        double w = Math.max(0, number(zone, "width", 0));
        double h = Math.max(0, number(zone, "height", 0));
        double angle = -Math.toRadians(number(zone, "rotation", 0));
        double cx = x + w / 2;
        double cy = y + h / 2;
        double localX = cx + (px - cx) * Math.cos(angle) - (py - cy) * Math.sin(angle);
        double localY = cy + (px - cx) * Math.sin(angle) + (py - cy) * Math.cos(angle);
        return localX >= x && localX <= x + w && localY >= y && localY <= y + h;
    }

    private static ZoneRef zoneFor(List<JsonNode> zones, Map<String, Integer> zoneNumbers, double px, double py) {
        JsonNode found = null;
        double foundArea = Double.MAX_VALUE;
        for (JsonNode zone : zones) {
            if (!zoneContains(zone, px, py)) {
                continue;
            }
            double area = Math.max(0, number(zone, "width", 0)) * Math.max(0, number(zone, "height", 0));
            if (found == null || area < foundArea) {
                found = zone;
                foundArea = area;
            }
        }
        if (found == null) {
            return null;
        }
        return new ZoneRef(found.path("zoneName").asText("").trim(), zoneNumbers.getOrDefault(found.path("id").asText(), 1));
    }

    private static int internalTableNumber(ZoneRef zone, int row) {
        if (zone == null || row < 1) {
            return row;
        }
        return zone.number() * 100 + Math.min(row, 99);
    }

    private static String zoneAttributes(ZoneRef zone, int displayRow) {
        if (zone == null) {
            return displayRow > 0 ? " data-display-row=\"" + displayRow + "\"" : "";
        }
        return " data-zone=\"" + escape(zone.name()) + "\" data-zone-number=\"" + zone.number()
                + "\" data-display-row=\"" + displayRow + "\"";
    }

    private void appendTable(StringBuilder svg, JsonNode object, String id, double x, double y, double w, double h,
                             double rotation, String style, List<SchemeMarkupAnalyzer.Issue> extra, String target,
                             ZoneRef zone) {
        int tableNumber = integer(object, "tableNumber", 0);
        int positionTable = internalTableNumber(zone, tableNumber);
        String zoneAttrs = zoneAttributes(zone, tableNumber);
        String shape = object.path("shape").asText("circle");
        double cx = x + w / 2;
        double cy = y + h / 2;
        String transform = rotation == 0 ? "" : " transform=\"rotate(" + num(rotation) + " " + num(cx) + " " + num(cy) + ")\"";

        svg.append("<g data-object-id=\"").append(id).append('"').append(transform).append(">\n");
        if ("rect".equals(shape)) {
            svg.append("<rect x=\"").append(num(x)).append("\" y=\"").append(num(y)).append("\" width=\"").append(num(w))
                    .append("\" height=\"").append(num(h)).append("\" rx=\"").append(num(Math.max(0, number(object, "radius", 12))))
                    .append('"').append(style).append(" data-table=\"").append(positionTable).append('"')
                    .append(zone == null ? "" : " data-row-marker=\"true\"").append(zoneAttrs).append("/>\n");
        } else {
            svg.append("<ellipse cx=\"").append(num(cx)).append("\" cy=\"").append(num(cy)).append("\" rx=\"")
                    .append(num(w / 2)).append("\" ry=\"").append(num(h / 2)).append('"').append(style)
                    .append(" data-table=\"").append(positionTable).append('"')
                    .append(zone == null ? "" : " data-row-marker=\"true\"").append(zoneAttrs).append("/>\n");
        }

        if (object.path("showNumber").asBoolean(true)) {
            double fontSize = Math.max(10, Math.min(w, h) * 0.45);
            svg.append("<text x=\"").append(num(cx)).append("\" y=\"").append(num(cy)).append("\" font-size=\"")
                    .append(num(fontSize))
                    .append("\" font-family=\"Arial, sans-serif\" font-weight=\"bold\" text-anchor=\"middle\" dominant-baseline=\"central\" fill=\"#ffffff\" pointer-events=\"none\">")
                    .append(tableNumber).append("</text>\n");
        }

        JsonNode chairs = object.path("chairs");
        double chairRadius = Math.max(1, number(object, "chairRadius", 19));
        String chairFill = color(object, "chairFill", "#505050");
        if (chairs.isArray()) {
            for (JsonNode chair : chairs) {
                int chairNumber = integer(chair, "number", 0);
                double dx = number(chair, "dx", 0);
                double dy = number(chair, "dy", 0);
                svg.append("<circle cx=\"").append(num(cx + dx)).append("\" cy=\"").append(num(cy + dy))
                        .append("\" r=\"").append(num(chairRadius)).append("\" fill=\"").append(chairFill)
                        .append("\" data-seat-id=\"").append(positionTable * 100 + chairNumber)
                        .append("\" data-table=\"").append(positionTable)
                        .append("\" data-chair=\"").append(chairNumber).append('"').append(zoneAttrs).append("/>\n");
            }
        }
        svg.append("</g>\n");

        if (tableNumber < 1) {
            extra.add(new SchemeMarkupAnalyzer.Issue("error", "TABLE_NUMBER",
                    "Номер стола должен быть больше нуля", List.of(target)));
        }
    }

    private void appendRowSeats(StringBuilder svg, List<JsonNode> seats, List<SchemeMarkupAnalyzer.Issue> extra,
                                List<JsonNode> zones, Map<String, Integer> zoneNumbers) {
        // Места рядов группируются по зоне и номеру ряда, перед каждой группой ставится метка ряда.
        java.util.Map<String, List<JsonNode>> groups = new java.util.TreeMap<>();
        Map<String, ZoneRef> groupZones = new HashMap<>();
        Map<String, Integer> groupRows = new HashMap<>();
        for (JsonNode seat : seats) {
            int row = integer(seat, "rowNumber", 0);
            int seatNumber = integer(seat, "seatNumber", 0);
            String target = "object:" + seat.path("id").asText();
            if (row < 1) {
                extra.add(new SchemeMarkupAnalyzer.Issue("warning", "SEAT_ROW_REQUIRED",
                        "У отдельного места не указан номер ряда. Такому месту автоматически назначается свободный номер ряда",
                        List.of(target)));
            }
            if (seatNumber < 1 || seatNumber > 99) {
                extra.add(new SchemeMarkupAnalyzer.Issue("warning", "SEAT_NUMBER_REQUIRED",
                        "У отдельного места не указан номер места от 1 до 99. Такому месту автоматически назначается свободный номер",
                        List.of(target)));
            }
            double centerX = coordinate(seat, "x") + Math.max(2, number(seat, "width", 38)) / 2;
            double centerY = coordinate(seat, "y") + Math.max(2, number(seat, "height", 38)) / 2;
            ZoneRef zone = zoneFor(zones, zoneNumbers, centerX, centerY);
            String key = String.format("%04d-%04d", zone == null ? 0 : zone.number(), Math.max(row, 0));
            groups.computeIfAbsent(key, ignored -> new ArrayList<>()).add(seat);
            groupZones.put(key, zone);
            groupRows.put(key, row);
        }
        for (Map.Entry<String, List<JsonNode>> group : groups.entrySet()) {
            int row = groupRows.get(group.getKey());
            ZoneRef zone = groupZones.get(group.getKey());
            int internalRow = internalTableNumber(zone, row);
            String zoneAttrs = zoneAttributes(zone, row);
            JsonNode first = group.getValue().get(0);
            double fx = coordinate(first, "x");
            double fy = coordinate(first, "y");
            svg.append("<g data-row=\"").append(row).append('"')
                    .append(zone == null ? "" : " data-zone=\"" + escape(zone.name()) + "\" data-zone-number=\"" + zone.number() + "\"")
                    .append(">\n");
            svg.append("<text x=\"").append(num(fx)).append("\" y=\"").append(num(fy - Math.max(10, number(first, "height", 30))))
                    .append("\" font-size=\"1\" fill=\"none\" data-table=\"").append(internalRow).append('"')
                    .append(zone == null ? "" : " data-row-marker=\"true\"").append(zoneAttrs).append("></text>\n");
            for (JsonNode seat : group.getValue()) {
                String id = seat.path("id").asText();
                int seatNumber = integer(seat, "seatNumber", 0);
                double x = coordinate(seat, "x");
                double y = coordinate(seat, "y");
                double w = Math.max(2, number(seat, "width", 38));
                double h = Math.max(2, number(seat, "height", 38));
                String fill = color(seat, "fill", "#505050");
                double rotation = number(seat, "rotation", 0);
                String transform = rotation == 0 ? "" : " transform=\"rotate(" + num(rotation) + " " + num(x + w / 2) + " " + num(y + h / 2) + ")\"";
                String attrs = " data-seat-id=\"" + (internalRow * 100 + seatNumber) + "\" data-table=\"" + internalRow
                        + "\" data-chair=\"" + seatNumber + "\"" + zoneAttrs;
                if ("rect".equals(seat.path("shape").asText("circle"))) {
                    svg.append("<rect data-object-id=\"").append(id).append("\" x=\"").append(num(x)).append("\" y=\"").append(num(y))
                            .append("\" width=\"").append(num(w)).append("\" height=\"").append(num(h)).append("\" rx=\"6\" fill=\"")
                            .append(fill).append('"').append(attrs).append(transform).append("/>\n");
                } else {
                    svg.append("<ellipse data-object-id=\"").append(id).append("\" cx=\"").append(num(x + w / 2)).append("\" cy=\"")
                            .append(num(y + h / 2)).append("\" rx=\"").append(num(w / 2)).append("\" ry=\"").append(num(h / 2))
                            .append("\" fill=\"").append(fill).append('"').append(attrs).append(transform).append("/>\n");
                }
                if (seat.path("showNumber").asBoolean(false)) {
                    svg.append("<text x=\"").append(num(x + w / 2)).append("\" y=\"").append(num(y + h / 2))
                            .append("\" font-size=\"").append(num(Math.min(w, h) * 0.5))
                            .append("\" font-family=\"Arial, sans-serif\" text-anchor=\"middle\" dominant-baseline=\"central\" fill=\"#ffffff\" pointer-events=\"none\">")
                            .append(seatNumber).append("</text>\n");
                }
            }
            svg.append("</g>\n");
        }

        // Видимые номера рядов у обоих концов каждого ряда.
        for (Map.Entry<String, List<JsonNode>> group : groups.entrySet()) {
            if (groupRows.get(group.getKey()) < 1) {
                continue;
            }
            List<JsonNode> rowSeats = group.getValue();
            double minX = Double.MAX_VALUE;
            double minY = Double.MAX_VALUE;
            double maxX = -Double.MAX_VALUE;
            double maxY = -Double.MAX_VALUE;
            double size = 0;
            for (JsonNode seat : rowSeats) {
                double x = coordinate(seat, "x");
                double y = coordinate(seat, "y");
                double w = Math.max(2, number(seat, "width", 38));
                double h = Math.max(2, number(seat, "height", 38));
                minX = Math.min(minX, x);
                minY = Math.min(minY, y);
                maxX = Math.max(maxX, x + w);
                maxY = Math.max(maxY, y + h);
                size = Math.max(size, Math.min(w, h));
            }
            double fontSize = Math.max(16, size * 0.8);
            double gap = Math.max(10, size * 0.45);
            String text = Integer.toString(groupRows.get(group.getKey()));
            if (maxY - minY > maxX - minX) {
                double x = (minX + maxX) / 2;
                appendRowNumber(svg, x, minY - gap, fontSize, "middle", text);
                appendRowNumber(svg, x, maxY + gap, fontSize, "middle", text);
            } else {
                double y = (minY + maxY) / 2;
                appendRowNumber(svg, minX - gap, y, fontSize, "end", text);
                appendRowNumber(svg, maxX + gap, y, fontSize, "start", text);
            }
        }
    }

    private static void appendRowNumber(StringBuilder svg, double x, double y, double fontSize, String anchor, String text) {
        svg.append("<text class=\"row-number\" x=\"").append(num(x)).append("\" y=\"").append(num(y))
                .append("\" font-size=\"").append(num(fontSize))
                .append("\" font-family=\"Arial, sans-serif\" text-anchor=\"").append(anchor)
                .append("\" dominant-baseline=\"central\" fill=\"#6c757d\" pointer-events=\"none\">")
                .append(text).append("</text>\n");
    }

    private static boolean outside(double x, double y, double w, double h, double width, double height) {
        return x < -1 || y < -1 || x + w > width + 1 || y + h > height + 1;
    }

    private static void validateImage(String dataUrl) {
        if (dataUrl.length() > MAX_BACKGROUND_CHARS) {
            throw new IllegalArgumentException("Фоновое изображение слишком большое");
        }
        var matcher = DATA_IMAGE.matcher(dataUrl);
        if (!matcher.matches()) {
            throw new IllegalArgumentException("Фон должен быть изображением PNG, JPEG или WebP");
        }
        try {
            Base64.getDecoder().decode(matcher.group(2).replaceAll("\\s", ""));
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Фоновое изображение повреждено");
        }
    }

    private static String paint(JsonNode object) {
        StringBuilder style = new StringBuilder();
        style.append(" fill=\"").append(color(object, "fill", "#D9D9D9")).append('"');
        String stroke = color(object, "stroke", "none");
        style.append(" stroke=\"").append(stroke).append('"');
        if (!"none".equals(stroke)) {
            style.append(" stroke-width=\"").append(num(Math.max(0, number(object, "strokeWidth", 2)))).append('"');
        }
        if (object.has("opacity")) {
            style.append(" opacity=\"").append(num(clamp(object.path("opacity").asDouble(1), 0, 1))).append('"');
        }
        return style.toString();
    }

    private static String color(JsonNode object, String field, String fallback) {
        String value = object.path(field).asText("");
        if (value.isBlank()) {
            return fallback;
        }
        value = value.trim();
        if (!COLOR.matcher(value).matches()) {
            throw new IllegalArgumentException("Некорректный цвет: " + value);
        }
        return escape(value);
    }

    private static double dimension(JsonNode node, String field, double fallback) {
        double value = number(node, field, fallback);
        if (value < 100 || value > 20000) {
            throw new IllegalArgumentException("Размер холста должен быть от 100 до 20000");
        }
        return value;
    }

    private static double coordinate(JsonNode node, String field) {
        double value = number(node, field, 0);
        if (Math.abs(value) > 100000) {
            throw new IllegalArgumentException("Координата объекта выходит за допустимые пределы");
        }
        return value;
    }

    private static double number(JsonNode node, String field, double fallback) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull() || !value.isNumber()) {
            return fallback;
        }
        double result = value.asDouble();
        if (Double.isNaN(result) || Double.isInfinite(result)) {
            return fallback;
        }
        return result;
    }

    private static int integer(JsonNode node, String field, int fallback) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull() || !value.isNumber()) {
            if (value != null && value.isTextual()) {
                try {
                    return Integer.parseInt(value.asText().trim());
                } catch (NumberFormatException ex) {
                    return fallback;
                }
            }
            return fallback;
        }
        return value.asInt();
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }

    private static String num(double value) {
        if (value == Math.rint(value) && Math.abs(value) < 1e12) {
            return Long.toString((long) value);
        }
        return String.format(Locale.ROOT, "%.2f", value);
    }

    private static String escape(String value) {
        if (value.length() > 500) {
            value = value.substring(0, 500);
        }
        return value.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&apos;");
    }

    private static Document parseXml(String svg) {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            factory.setXIncludeAware(false);
            factory.setExpandEntityReferences(false);
            factory.setNamespaceAware(true);
            return factory.newDocumentBuilder().parse(new InputSource(new StringReader(svg)));
        } catch (Exception ex) {
            throw new IllegalArgumentException("Не удалось разобрать SVG: " + ex.getMessage());
        }
    }

    private static String serialize(Document document) {
        try {
            TransformerFactory factory = TransformerFactory.newInstance();
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            Transformer transformer = factory.newTransformer();
            transformer.setOutputProperty(OutputKeys.OMIT_XML_DECLARATION, "yes");
            StringWriter writer = new StringWriter();
            transformer.transform(new DOMSource(document), new StreamResult(writer));
            return writer.toString();
        } catch (Exception ex) {
            throw new IllegalArgumentException("Не удалось сохранить SVG");
        }
    }

    private static void collect(Node node, List<Element> elements) {
        if (node == null) {
            return;
        }
        if (node.getNodeType() == Node.ELEMENT_NODE) {
            elements.add((Element) node);
        }
        NodeList children = node.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            collect(children.item(i), elements);
        }
    }

    private static String localName(Element element) {
        String name = element.getLocalName() != null ? element.getLocalName() : element.getTagName();
        int colon = name.indexOf(':');
        if (colon >= 0) {
            name = name.substring(colon + 1);
        }
        return name.toLowerCase(Locale.ROOT);
    }
}
