package com.surnekev.ticketing.service.scheme;

import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Отдельные места редактора без номера ряда экспортируются в группу data-row="0"
 * с data-table="0". Такая группа относится к отдельным местам, а не к танцполу:
 * каждому месту назначается свободный номер ряда и номер места, чтобы ему можно
 * было задать категорию и цену и выбрать его на странице покупки.
 * Та же нумерация выполняется в frontend/src/utils/unnumberedRowSeats.ts.
 */
public final class UnnumberedRowSeats {

    public record Result(int seats, List<Integer> rows) {
    }

    private UnnumberedRowSeats() {
    }

    public static Result normalize(Element root) {
        List<Element> all = new ArrayList<>();
        collect(root, all);

        List<Element> groups = new ArrayList<>();
        Set<Integer> usedRows = new HashSet<>();
        for (Element element : all) {
            if ("g".equals(localName(element)) && element.hasAttribute("data-row")) {
                Integer row = number(element.getAttribute("data-row"));
                if (row != null && row < 1 && !seatElements(element).isEmpty()) {
                    groups.add(element);
                    continue;
                }
                if (row != null && row > 0) {
                    usedRows.add(row);
                }
            }
            if (element.hasAttribute("data-table")) {
                Integer table = number(element.getAttribute("data-table"));
                if (table != null && table > 0 && table < 100 && !insideUnnumberedGroup(element)) {
                    usedRows.add(table);
                }
            }
        }

        int seats = 0;
        List<Integer> rows = new ArrayList<>();
        for (Element group : groups) {
            Integer zoneNumber = number(group.getAttribute("data-zone-number"));
            Set<Integer> zoneUsedRows = zoneNumber != null && zoneNumber > 0 ? zoneRows(all, group, zoneNumber) : usedRows;
            int row = 1;
            while (zoneUsedRows.contains(row)) {
                row++;
            }
            zoneUsedRows.add(row);
            rows.add(row);
            group.setAttribute("data-row", String.valueOf(row));
            group.setAttribute("data-display-row", String.valueOf(row));
            int positionRow = zoneNumber != null && zoneNumber > 0 ? zoneNumber * 100 + Math.min(row, 99) : row;

            List<Element> seatElements = seatElements(group);
            Set<Integer> usedChairs = new HashSet<>();
            Set<Element> keepChair = new HashSet<>();
            for (Element seat : seatElements) {
                Integer chair = number(seat.getAttribute("data-chair"));
                if (chair != null && chair >= 1 && chair <= 99 && usedChairs.add(chair)) {
                    keepChair.add(seat);
                }
            }

            int next = 1;
            for (Element seat : seatElements) {
                int previous = number(seat.getAttribute("data-chair")) == null ? 0 : number(seat.getAttribute("data-chair"));
                int chair;
                if (keepChair.contains(seat)) {
                    chair = previous;
                } else {
                    while (next <= 99 && usedChairs.contains(next)) {
                        next++;
                    }
                    chair = next <= 99 ? next : previous;
                    usedChairs.add(chair);
                }
                seat.setAttribute("data-table", String.valueOf(positionRow));
                seat.setAttribute("data-chair", String.valueOf(chair));
                seat.setAttribute("data-seat-id", String.valueOf(positionRow * 100 + chair));
                seat.setAttribute("data-display-row", String.valueOf(row));
                updateLabel(seat, previous, chair);
                seats++;
            }

            NodeList markers = group.getElementsByTagName("*");
            for (int i = 0; i < markers.getLength(); i++) {
                Element marker = (Element) markers.item(i);
                if ("text".equals(localName(marker)) && "0".equals(marker.getAttribute("data-table").trim())
                        && !marker.hasAttribute("data-seat-id")) {
                    marker.setAttribute("data-table", String.valueOf(positionRow));
                    marker.setAttribute("data-display-row", String.valueOf(row));
                    if (zoneNumber != null && zoneNumber > 0) {
                        marker.setAttribute("data-row-marker", "true");
                    }
                }
            }
        }
        return new Result(seats, rows);
    }

    private static void updateLabel(Element seat, int previous, int chair) {
        Node sibling = seat.getNextSibling();
        while (sibling != null && sibling.getNodeType() != Node.ELEMENT_NODE) {
            sibling = sibling.getNextSibling();
        }
        if (sibling instanceof Element label && "text".equals(localName(label))
                && !label.hasAttribute("data-table")
                && label.getTextContent().trim().equals(String.valueOf(previous))) {
            label.setTextContent(String.valueOf(chair));
        }
    }

    private static List<Element> seatElements(Element group) {
        List<Element> seats = new ArrayList<>();
        NodeList nodes = group.getElementsByTagName("*");
        for (int i = 0; i < nodes.getLength(); i++) {
            Element element = (Element) nodes.item(i);
            String tag = localName(element);
            if (("ellipse".equals(tag) || "circle".equals(tag) || "rect".equals(tag))
                    && element.hasAttribute("data-object-id")
                    && element.hasAttribute("data-seat-id")
                    && element.hasAttribute("data-chair")) {
                seats.add(element);
            }
        }
        return seats;
    }

    private static Set<Integer> zoneRows(List<Element> all, Element group, int zoneNumber) {
        Set<Integer> rows = new HashSet<>();
        for (Element element : all) {
            if (element == group) {
                continue;
            }
            Integer elementZone = number(element.getAttribute("data-zone-number"));
            if (elementZone == null || elementZone != zoneNumber) {
                continue;
            }
            Integer display = number(element.getAttribute("data-display-row"));
            if (display == null && "g".equals(localName(element))) {
                display = number(element.getAttribute("data-row"));
            }
            if (display != null && display > 0) {
                rows.add(display);
            }
        }
        return rows;
    }

    private static boolean insideUnnumberedGroup(Element element) {
        Node parent = element.getParentNode();
        while (parent instanceof Element group) {
            if ("g".equals(localName(group)) && group.hasAttribute("data-row")) {
                Integer row = number(group.getAttribute("data-row"));
                return row != null && row < 1;
            }
            parent = parent.getParentNode();
        }
        return false;
    }

    private static void collect(Node node, List<Element> elements) {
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

    private static Integer number(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return (int) Double.parseDouble(value.trim());
        } catch (NumberFormatException ex) {
            return null;
        }
    }
}
