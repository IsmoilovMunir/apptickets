package com.surnekev.ticketing.service.scheme;

import org.springframework.stereotype.Component;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Читает разметку мест так же, как публичная карта зала HallMap.vue,
 * и собирает ошибки, из-за которых схему нельзя публиковать.
 */
@Component
public class SchemeMarkupAnalyzer {

    public record Issue(String level, String code, String message, List<String> targets) {
        public Issue(String level, String code, String message) {
            this(level, code, message, List.of());
        }
    }

    public record TableLayout(int tableNumber, int chairsCount, List<Integer> chairs, boolean hasMarker) {
    }

    public record Report(
            int tablesCount,
            int seatsCount,
            boolean hasDanceFloor,
            int danceFloorElements,
            Integer danceFloorCapacity,
            int unmarkedCircles,
            List<TableLayout> tables,
            List<Issue> errors,
            List<Issue> warnings,
            boolean publishable
    ) {
    }

    private record SeatNode(Integer rawSeatId, Integer table, Integer chair, Integer ownTable, boolean danceFloor, String target) {
    }

    public Report analyze(String svg, List<String> sanitizerWarnings) {
        List<Issue> errors = new ArrayList<>();
        List<Issue> warnings = new ArrayList<>();
        if (sanitizerWarnings != null) {
            for (String warning : sanitizerWarnings) {
                warnings.add(new Issue("warning", "SANITIZED", warning));
            }
        }

        Document document;
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            factory.setXIncludeAware(false);
            factory.setExpandEntityReferences(false);
            factory.setNamespaceAware(true);
            document = factory.newDocumentBuilder().parse(new InputSource(new StringReader(svg)));
        } catch (Exception ex) {
            errors.add(new Issue("error", "INVALID_SVG", "SVG не удалось разобрать: " + ex.getMessage()));
            return new Report(0, 0, false, 0, null, 0, List.of(), errors, warnings, false);
        }

        UnnumberedRowSeats.Result unnumbered = UnnumberedRowSeats.normalize(document.getDocumentElement());
        if (unnumbered.seats() > 0) {
            warnings.add(new Issue("warning", "SEAT_ROW_ASSIGNED",
                    "У отдельных мест не указан номер ряда: " + unnumbered.seats()
                            + ". Они продаются как отдельные места ряда "
                            + unnumbered.rows().stream().map(String::valueOf).reduce((a, b) -> a + ", " + b).orElse("")
                            + ", и каждому можно назначить категорию и цену"));
        }

        List<Element> elements = new ArrayList<>();
        collect(document.getDocumentElement(), elements);
        Map<Element, Integer> elementIndex = new java.util.IdentityHashMap<>();
        for (int i = 0; i < elements.size(); i++) {
            elementIndex.put(elements.get(i), i);
        }
        List<String> danceFloorTargets = new ArrayList<>();
        Map<String, List<String>> positionTargets = new LinkedHashMap<>();
        Map<Integer, List<String>> markerTargets = new TreeMap<>();

        List<Integer> tableMarkers = new ArrayList<>();
        List<SeatNode> seats = new ArrayList<>();
        List<Integer> danceFloorCapacities = new ArrayList<>();
        int danceFloorElements = 0;
        int unmarkedCircles = 0;
        Integer currentTable = null;
        Map<Integer, Integer> rawSeatIds = new LinkedHashMap<>();
        int mismatchedIds = 0;
        List<String> mismatchExamples = new ArrayList<>();
        int seatsWithoutChair = 0;

        for (Element element : elements) {
            Map<String, String> attrs = attributes(element);
            String tag = localName(element);
            boolean marked = attrs.containsKey("data-seat-id") || attrs.containsKey("data-table") || attrs.containsKey("data-chair");
            String fill = attrs.getOrDefault("fill", "").trim();
            boolean orangeDanceFloor = tag.equals("circle") && fill.equalsIgnoreCase("#E46904") && !attrs.containsKey("data-table");

            if (tag.equals("circle") && !marked && !orangeDanceFloor) {
                unmarkedCircles++;
            }

            Integer seatIdAttr = number(first(attrs, "data-seat-id", "data-seat", "data-seat-number", "data-seatindex"));
            boolean danceFloorById = attrs.containsKey("data-seat-id") && seatIdAttr != null && seatIdAttr == 7
                    && !attrs.containsKey("data-chair");
            Integer explicitTable = number(attrs.get("data-table"));
            Integer explicitChair = number(attrs.get("data-chair"));
            boolean explicitPosition = explicitTable != null && explicitTable > 0
                    && explicitChair != null && explicitChair > 0;
            String elementTarget = "element:" + elementIndex.getOrDefault(element, -1);
            Integer tableAttr = number(first(attrs, "data-table", "data-table-number", "data-tablenumber"));

            if ((tableAttr != null && tableAttr == 0) || danceFloorById || orangeDanceFloor) {
                danceFloorElements++;
                Integer capacity = number(attrs.get("data-dance-floor-capacity"));
                if (capacity != null) {
                    danceFloorCapacities.add(capacity);
                }
                if (tableAttr != null && tableAttr == 0 && !attrs.containsKey("data-seat-id") && !attrs.containsKey("data-chair")) {
                    // Карта зала запоминает стол 0 как текущий для следующих стульев.
                    currentTable = 0;
                }
                if (orangeDanceFloor && !marked) {
                    warnings.add(new Issue("warning", "DANCE_FLOOR_BY_COLOR",
                            "Круг с цветом #E46904 без разметки карта зала считает танцполом",
                            List.of(elementTarget)));
                }
                danceFloorTargets.add(elementTarget);
                continue;
            }

            if (!marked) {
                continue;
            }

            boolean seatNode = !attrs.containsKey("data-row-marker") && (attrs.containsKey("data-seat-id")
                    || attrs.containsKey("data-chair")
                    || (tableAttr != null && tableAttr >= 100));

            if (tableAttr != null && !seatNode) {
                currentTable = tableAttr;
                tableMarkers.add(tableAttr);
                markerTargets.computeIfAbsent(tableAttr, ignored -> new ArrayList<>()).add(elementTarget);
                continue;
            }

            Integer tableNumber = tableAttr;
            Integer chairNumber = number(first(attrs, "data-chair", "data-chair-number", "data-seatindex", "data-seat"));

            if (tableNumber != null && tableNumber >= 100 && chairNumber == null) {
                int[] composite = derive(tableNumber);
                tableNumber = composite[0];
                if (composite[1] >= 0) {
                    chairNumber = composite[1];
                }
            }

            if ((tableNumber == null || tableNumber == 0 || chairNumber == null || chairNumber == 0) && seatIdAttr != null) {
                int[] composite = derive(seatIdAttr);
                if (tableNumber == null || tableNumber == 0) {
                    tableNumber = composite[0];
                }
                if ((chairNumber == null || chairNumber == 0) && composite[1] >= 0) {
                    chairNumber = composite[1];
                }
            }

            Integer ownTable = tableNumber;
            if (explicitPosition) {
                tableNumber = explicitTable;
                chairNumber = explicitChair;
                ownTable = explicitTable;
            } else if (currentTable != null && seatNode) {
                tableNumber = currentTable;
            }

            if (seatIdAttr != null) {
                rawSeatIds.merge(seatIdAttr, 1, Integer::sum);
            }
            if (seatIdAttr != null && seatIdAttr >= 100 && ownTable != null && tableNumber != null
                    && derive(seatIdAttr)[0] != tableNumber) {
                mismatchedIds++;
                if (mismatchExamples.size() < 5) {
                    mismatchExamples.add("data-seat-id=\"" + seatIdAttr + "\" относится к столу " + tableNumber);
                }
            }
            if (chairNumber == null) {
                seatsWithoutChair++;
            }
            seats.add(new SeatNode(seatIdAttr, tableNumber, chairNumber, ownTable, false, elementTarget));
            if (chairNumber != null && tableNumber != null) {
                positionTargets.computeIfAbsent(tableNumber + "-" + chairNumber, ignored -> new ArrayList<>()).add(elementTarget);
            }
        }

        Map<Integer, Integer> markerCounts = new TreeMap<>();
        for (Integer marker : tableMarkers) {
            markerCounts.merge(marker, 1, Integer::sum);
        }
        for (Map.Entry<Integer, Integer> entry : markerCounts.entrySet()) {
            List<String> targets = markerTargets.getOrDefault(entry.getKey(), List.of());
            if (entry.getKey() < 1) {
                errors.add(new Issue("error", "TABLE_NUMBER",
                        "Номер стола " + entry.getKey() + " должен быть больше нуля", targets));
            }
            if (entry.getValue() > 1) {
                errors.add(new Issue("error", "DUPLICATE_TABLE",
                        "Стол " + entry.getKey() + " отмечен на схеме " + entry.getValue() + " раза", targets));
            }
        }

        Map<String, Integer> positions = new LinkedHashMap<>();
        Map<Integer, Set<Integer>> chairsByTable = new TreeMap<>();
        int seatsCount = 0;
        for (SeatNode seat : seats) {
            if (seat.chair() == null) {
                continue;
            }
            seatsCount++;
            if (seat.chair() < 1 || seat.chair() > 99) {
                errors.add(new Issue("error", "CHAIR_NUMBER",
                        "Номер стула " + seat.chair() + " у стола " + seat.table() + " должен быть от 1 до 99"));
            }
            if (seat.table() == null || seat.table() < 1) {
                errors.add(new Issue("error", "SEAT_WITHOUT_TABLE",
                        "Стул " + seat.chair() + " не относится ни к одному столу"));
                continue;
            }
            String key = seat.table() + "-" + seat.chair();
            positions.merge(key, 1, Integer::sum);
            chairsByTable.computeIfAbsent(seat.table(), ignored -> new TreeSet<>()).add(seat.chair());
        }
        for (Map.Entry<String, Integer> entry : positions.entrySet()) {
            if (entry.getValue() > 1) {
                String[] parts = entry.getKey().split("-");
                errors.add(new Issue("error", "DUPLICATE_SEAT",
                        "Стол " + parts[0] + ", стул " + parts[1] + " встречается на схеме " + entry.getValue() + " раза",
                        positionTargets.getOrDefault(entry.getKey(), List.of())));
            }
        }

        if (seatsWithoutChair > 0) {
            errors.add(new Issue("error", "SEAT_WITHOUT_CHAIR",
                    "Элементов с разметкой места, у которых не определён номер стула: " + seatsWithoutChair));
        }

        List<Integer> duplicateRaw = rawSeatIds.entrySet().stream()
                .filter(entry -> entry.getValue() > 1)
                .map(Map.Entry::getKey)
                .sorted()
                .toList();
        if (!duplicateRaw.isEmpty()) {
            warnings.add(new Issue("warning", "DUPLICATE_SEAT_ID",
                    "Повторяются идентификаторы data-seat-id: " + join(duplicateRaw)
                            + ". Карта зала определяет стол стула по ближайшему предшествующему столу, поэтому проверьте, что каждый стул относится к нужному столу"));
        }
        if (mismatchedIds > 0) {
            warnings.add(new Issue("warning", "SEAT_ID_MISMATCH",
                    "У " + mismatchedIds + " стульев номер в data-seat-id указывает на другой стол, чем предшествующий стол на схеме: "
                            + String.join("; ", mismatchExamples)));
        }

        Set<Integer> allTables = new TreeSet<>(markerCounts.keySet());
        allTables.addAll(chairsByTable.keySet());
        List<TableLayout> tables = new ArrayList<>();
        for (Integer table : allTables) {
            if (table == null || table < 1) {
                continue;
            }
            Set<Integer> chairs = chairsByTable.getOrDefault(table, Set.of());
            boolean hasMarker = markerCounts.containsKey(table);
            tables.add(new TableLayout(table, chairs.size(), new ArrayList<>(chairs), hasMarker));
            if (chairs.isEmpty()) {
                warnings.add(new Issue("warning", "TABLE_WITHOUT_CHAIRS", "У стола " + table + " нет стульев"));
            }
            if (!hasMarker) {
                warnings.add(new Issue("warning", "CHAIRS_WITHOUT_TABLE",
                        "У стульев стола " + table + " на схеме нет элемента самого стола с data-table=\"" + table + "\""));
            }
        }

        List<Integer> numbered = tables.stream().map(TableLayout::tableNumber).sorted().toList();
        boolean zoned = elements.stream().anyMatch(element -> element.hasAttribute("data-zone-name") || element.hasAttribute("data-zone"));
        if (numbered.size() > 1 && !zoned) {
            List<Integer> gaps = new ArrayList<>();
            for (int n = numbered.get(0); n < numbered.get(numbered.size() - 1); n++) {
                if (!numbered.contains(n)) {
                    gaps.add(n);
                }
            }
            if (!gaps.isEmpty()) {
                warnings.add(new Issue("warning", "TABLE_GAPS", "В нумерации столов пропущены номера: " + join(gaps)));
            }
        }

        if (unmarkedCircles > 0) {
            warnings.add(new Issue("warning", "UNMARKED_CIRCLES",
                    "Кругов без разметки мест: " + unmarkedCircles + ". Если среди них есть столы или стулья, им нужна разметка"));
        }

        if (danceFloorElements > 1) {
            warnings.add(new Issue("warning", "MULTIPLE_DANCE_FLOORS",
                    "Элементов танцпола на схеме: " + danceFloorElements + ". Все они относятся к одному танцполу",
                    danceFloorTargets));
        }

        Integer capacity = danceFloorCapacities.stream().max(Comparator.naturalOrder()).orElse(null);
        if (danceFloorElements > 0 && (capacity == null || capacity <= 0)) {
            warnings.add(new Issue("warning", "DANCE_FLOOR_CAPACITY",
                    "У танцпола не указана вместимость. Её нужно будет задать при создании мест мероприятия",
                    danceFloorTargets));
        }

        if (seatsCount == 0 && danceFloorElements == 0) {
            errors.add(new Issue("error", "NO_SEATS",
                    "На схеме нет размеченных мест и танцпола. Добавьте атрибуты data-table и data-seat-id"));
        }

        return new Report(
                tables.size(),
                seatsCount,
                danceFloorElements > 0,
                danceFloorElements,
                capacity,
                unmarkedCircles,
                tables,
                dedupe(errors),
                dedupe(warnings),
                errors.isEmpty()
        );
    }

    private static List<Issue> dedupe(List<Issue> issues) {
        Set<String> seen = new LinkedHashSet<>();
        List<Issue> result = new ArrayList<>();
        for (Issue issue : issues) {
            if (seen.add(issue.code() + "|" + issue.message())) {
                result.add(issue);
            }
        }
        return result;
    }

    private static String join(List<Integer> values) {
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < values.size(); i++) {
            if (i > 0) {
                builder.append(", ");
            }
            builder.append(values.get(i));
        }
        return builder.toString();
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

    private static Map<String, String> attributes(Element element) {
        Map<String, String> result = new LinkedHashMap<>();
        NamedNodeMap map = element.getAttributes();
        for (int i = 0; i < map.getLength(); i++) {
            Node attr = map.item(i);
            String name = attr.getNodeName().toLowerCase(Locale.ROOT);
            int colon = name.indexOf(':');
            result.put(name, attr.getNodeValue());
            if (colon >= 0) {
                result.putIfAbsent(name.substring(colon + 1), attr.getNodeValue());
            }
        }
        return result;
    }

    private static String localName(Element element) {
        String name = element.getLocalName() != null ? element.getLocalName() : element.getTagName();
        int colon = name.indexOf(':');
        if (colon >= 0) {
            name = name.substring(colon + 1);
        }
        return name.toLowerCase(Locale.ROOT);
    }

    private static String first(Map<String, String> attrs, String... names) {
        for (String name : names) {
            if (attrs.containsKey(name)) {
                return attrs.get(name);
            }
        }
        return null;
    }

    private static Integer number(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            double numeric = Double.parseDouble(value.trim());
            if (Double.isNaN(numeric) || Double.isInfinite(numeric)) {
                return null;
            }
            return (int) numeric;
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    /** Возвращает номер стола и номер стула; -1 означает, что номер стула не определён. */
    private static int[] derive(int value) {
        int normalized = Math.abs(value);
        if (normalized < 100) {
            return new int[]{normalized, -1};
        }
        int remainder = normalized % 100;
        return new int[]{normalized / 100, remainder == 0 ? -1 : remainder};
    }
}
