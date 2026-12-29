package com.surnekev.ticketing.service.scheme;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;

import javax.xml.parsers.DocumentBuilderFactory;
import java.io.StringReader;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Читает зону и номер ряда каждого места из SVG схемы.
 * Ключ позиции: внутренний номер ряда или стола и номер места.
 */
public final class SchemeSeatZones {

    public record Location(String zoneName, Integer displayRow) {
    }

    private SchemeSeatZones() {
    }

    public static Map<String, Location> read(String svg) {
        Map<String, Location> locations = new LinkedHashMap<>();
        if (svg == null || svg.isBlank()) {
            return locations;
        }
        Document document;
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            document = factory.newDocumentBuilder().parse(new InputSource(new StringReader(svg)));
        } catch (Exception ex) {
            return locations;
        }
        UnnumberedRowSeats.normalize(document.getDocumentElement());
        NodeList nodes = document.getDocumentElement().getElementsByTagName("*");
        for (int i = 0; i < nodes.getLength(); i++) {
            Element element = (Element) nodes.item(i);
            if (!element.hasAttribute("data-chair") || element.hasAttribute("data-row-marker")) {
                continue;
            }
            Integer table = number(element.getAttribute("data-table"));
            Integer chair = number(element.getAttribute("data-chair"));
            if (table == null || table < 1 || chair == null || chair < 1) {
                continue;
            }
            String zone = element.getAttribute("data-zone").trim();
            Integer displayRow = number(element.getAttribute("data-display-row"));
            if (zone.isEmpty() && displayRow == null) {
                Node parent = element.getParentNode();
                while (parent instanceof Element group) {
                    if (zone.isEmpty()) {
                        zone = group.getAttribute("data-zone").trim();
                    }
                    parent = parent.getParentNode();
                }
            }
            locations.putIfAbsent(table + "-" + chair, new Location(zone.isEmpty() ? null : zone,
                    displayRow == null || displayRow < 1 ? table : displayRow));
        }
        return locations;
    }

    public static boolean hasZones(String svg) {
        return svg != null && (svg.contains("data-zone-name=") || svg.contains("data-zone="));
    }

    private static String localName(Element element) {
        String name = element.getLocalName() != null ? element.getLocalName() : element.getTagName();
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
