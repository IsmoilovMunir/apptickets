package com.surnekev.ticketing.service.scheme;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import org.springframework.stereotype.Component;

/**
 * Очищает SVG перед сохранением в библиотеку.
 * Разбор терпим к ошибкам ручной правки, которые браузер пропускает,
 * например к лишнему значению в кавычках без имени атрибута.
 * Результат записывается как корректный XML.
 */
@Component
public class SvgSanitizer {

    public static final int MAX_BYTES = 10 * 1024 * 1024;

    private static final Set<String> REMOVED_ELEMENTS = Set.of(
            "script", "foreignobject", "iframe", "frame", "object", "embed", "applet",
            "audio", "video", "handler", "listener",
            "animate", "animatemotion", "animatetransform", "set",
            "meta", "link", "base"
    );

    private static final Pattern DANGEROUS_STYLE = Pattern.compile(
            "(?i)(javascript\\s*:|expression\\s*\\(|behavior\\s*:|@import|-moz-binding|url\\s*\\(\\s*['\"]?\\s*(?!#|data:image/))"
    );

    private static final Pattern SAFE_DATA_IMAGE = Pattern.compile(
            "(?i)^data:image/(png|jpeg|jpg|gif|webp);base64,[a-z0-9+/=\\s]+$"
    );

    public record Result(String svg, List<String> warnings) {
    }

    public Result sanitize(String source) {
        if (source == null || source.isBlank()) {
            throw new IllegalArgumentException("Файл SVG пустой");
        }
        if (source.length() > MAX_BYTES) {
            throw new IllegalArgumentException("Файл SVG больше 10 МБ");
        }
        String input = source.charAt(0) == '\uFEFF' ? source.substring(1) : source;
        if (!Pattern.compile("(?i)<svg[\\s>/]").matcher(input).find()) {
            throw new IllegalArgumentException("Файл не содержит SVG");
        }

        Parser parser = new Parser(input);
        parser.parse();
        String svg = parser.output.toString().trim();
        if (!parser.sawSvg) {
            throw new IllegalArgumentException("Файл не содержит SVG");
        }
        return new Result(svg, new ArrayList<>(parser.warnings));
    }

    private static final class Frame {
        final String name;
        final boolean skip;

        Frame(String name, boolean skip) {
            this.name = name;
            this.skip = skip;
        }
    }

    private static final class Parser {
        private final String input;
        private final StringBuilder output = new StringBuilder();
        private final Deque<Frame> stack = new ArrayDeque<>();
        private final Set<String> warnings = new LinkedHashSet<>();
        private int pos;
        private boolean sawSvg;
        private boolean rootClosed;
        private int skippedDepth;

        Parser(String input) {
            this.input = input;
        }

        private boolean skipping() {
            return skippedDepth > 0;
        }

        void parse() {
            int length = input.length();
            while (pos < length) {
                char c = input.charAt(pos);
                if (c != '<') {
                    int next = input.indexOf('<', pos);
                    if (next < 0) {
                        next = length;
                    }
                    if (!skipping() && sawSvg && !rootClosed) {
                        appendText(input.substring(pos, next), insideStyle());
                    }
                    pos = next;
                    continue;
                }

                if (input.startsWith("<!--", pos)) {
                    int end = input.indexOf("-->", pos + 4);
                    pos = end < 0 ? length : end + 3;
                    continue;
                }
                if (input.startsWith("<![CDATA[", pos)) {
                    int end = input.indexOf("]]>", pos + 9);
                    int contentEnd = end < 0 ? length : end;
                    if (!skipping() && sawSvg && !rootClosed) {
                        appendText(input.substring(pos + 9, contentEnd), insideStyle());
                    }
                    pos = end < 0 ? length : end + 3;
                    continue;
                }
                if (input.startsWith("<?", pos)) {
                    int end = input.indexOf("?>", pos + 2);
                    pos = end < 0 ? length : end + 2;
                    continue;
                }
                if (input.startsWith("<!", pos)) {
                    pos = skipDeclaration(pos);
                    warnings.add("Из SVG удалено объявление DOCTYPE или служебная конструкция");
                    continue;
                }
                if (input.startsWith("</", pos)) {
                    readClosingTag();
                    continue;
                }
                if (pos + 1 < length && (Character.isLetter(input.charAt(pos + 1)) || input.charAt(pos + 1) == '_')) {
                    readOpeningTag();
                    continue;
                }
                if (!skipping() && sawSvg && !rootClosed) {
                    output.append("&lt;");
                }
                pos++;
            }

            while (!stack.isEmpty()) {
                Frame frame = stack.pop();
                if (frame.skip) {
                    skippedDepth--;
                } else if (!skipping()) {
                    output.append("</").append(frame.name).append('>');
                    warnings.add("В SVG были незакрытые элементы, они закрыты при сохранении");
                }
            }
        }

        private boolean insideStyle() {
            Frame top = stack.peek();
            return top != null && localName(top.name).equals("style");
        }

        private int skipDeclaration(int start) {
            int i = start + 2;
            int brackets = 0;
            char quote = 0;
            while (i < input.length()) {
                char c = input.charAt(i);
                if (quote != 0) {
                    if (c == quote) {
                        quote = 0;
                    }
                } else if (c == '"' || c == '\'') {
                    quote = c;
                } else if (c == '[') {
                    brackets++;
                } else if (c == ']') {
                    brackets = Math.max(0, brackets - 1);
                } else if (c == '>' && brackets == 0) {
                    return i + 1;
                }
                i++;
            }
            return input.length();
        }

        private void readClosingTag() {
            int i = pos + 2;
            int nameStart = i;
            while (i < input.length() && isNameChar(input.charAt(i))) {
                i++;
            }
            String name = input.substring(nameStart, i);
            int end = input.indexOf('>', i);
            pos = end < 0 ? input.length() : end + 1;

            if (stack.isEmpty()) {
                return;
            }
            boolean found = false;
            for (Frame frame : stack) {
                if (frame.name.equalsIgnoreCase(name)) {
                    found = true;
                    break;
                }
            }
            if (!found) {
                return;
            }
            while (!stack.isEmpty()) {
                Frame frame = stack.pop();
                if (frame.skip) {
                    skippedDepth--;
                } else if (!skipping()) {
                    output.append("</").append(frame.name).append('>');
                }
                if (frame.name.equalsIgnoreCase(name)) {
                    if (stack.isEmpty() && localName(frame.name).equals("svg")) {
                        rootClosed = true;
                    }
                    break;
                }
                if (!frame.skip) {
                    warnings.add("В SVG были неправильно вложенные элементы, структура исправлена при сохранении");
                }
            }
        }

        private void readOpeningTag() {
            int i = pos + 1;
            int nameStart = i;
            while (i < input.length() && isNameChar(input.charAt(i))) {
                i++;
            }
            String name = input.substring(nameStart, i);
            String local = localName(name);

            Map<String, String> attributes = new LinkedHashMap<>();
            boolean selfClosing = false;
            boolean stray = false;

            while (i < input.length()) {
                while (i < input.length() && Character.isWhitespace(input.charAt(i))) {
                    i++;
                }
                if (i >= input.length()) {
                    break;
                }
                char c = input.charAt(i);
                if (c == '>') {
                    i++;
                    break;
                }
                if (c == '/' && i + 1 < input.length() && input.charAt(i + 1) == '>') {
                    selfClosing = true;
                    i += 2;
                    break;
                }
                if (c == '/') {
                    i++;
                    continue;
                }
                if (c == '"' || c == '\'') {
                    int end = input.indexOf(c, i + 1);
                    i = end < 0 ? input.length() : end + 1;
                    stray = true;
                    continue;
                }

                int attrStart = i;
                while (i < input.length()) {
                    char a = input.charAt(i);
                    if (Character.isWhitespace(a) || a == '=' || a == '>' || a == '/' || a == '"' || a == '\'') {
                        break;
                    }
                    i++;
                }
                String attrName = input.substring(attrStart, i);
                if (attrName.isEmpty()) {
                    i++;
                    stray = true;
                    continue;
                }
                int look = i;
                while (look < input.length() && Character.isWhitespace(input.charAt(look))) {
                    look++;
                }
                String value = "";
                if (look < input.length() && input.charAt(look) == '=') {
                    look++;
                    while (look < input.length() && Character.isWhitespace(input.charAt(look))) {
                        look++;
                    }
                    if (look < input.length() && (input.charAt(look) == '"' || input.charAt(look) == '\'')) {
                        char quote = input.charAt(look);
                        int end = input.indexOf(quote, look + 1);
                        if (end < 0) {
                            value = input.substring(look + 1);
                            look = input.length();
                        } else {
                            value = input.substring(look + 1, end);
                            look = end + 1;
                        }
                    } else {
                        int valueStart = look;
                        while (look < input.length() && !Character.isWhitespace(input.charAt(look))
                                && input.charAt(look) != '>' && input.charAt(look) != '/') {
                            look++;
                        }
                        value = input.substring(valueStart, look);
                    }
                    i = look;
                }
                if (isValidName(attrName) && !attributes.containsKey(attrName)) {
                    attributes.put(attrName, decodeEntities(value));
                } else if (attributes.containsKey(attrName)) {
                    warnings.add("В SVG повторялся атрибут «" + attrName + "», сохранено первое значение");
                }
            }
            pos = i;

            if (stray) {
                warnings.add("В SVG найдено значение без имени атрибута, оно удалено при сохранении");
            }

            if (rootClosed) {
                return;
            }

            boolean removed = REMOVED_ELEMENTS.contains(local);
            if (!sawSvg) {
                if (!local.equals("svg")) {
                    return;
                }
                sawSvg = true;
            }

            if (skipping()) {
                if (!selfClosing) {
                    stack.push(new Frame(name, true));
                    skippedDepth++;
                }
                return;
            }

            if (removed) {
                warnings.add("Из SVG удалён элемент <" + local + ">");
                if (!selfClosing) {
                    stack.push(new Frame(name, true));
                    skippedDepth++;
                }
                return;
            }

            Map<String, String> cleanAttributes = cleanAttributes(local, attributes);
            boolean closeImmediately = selfClosing;

            output.append('<').append(name);
            for (Map.Entry<String, String> entry : cleanAttributes.entrySet()) {
                output.append(' ').append(entry.getKey()).append("=\"").append(escapeAttribute(entry.getValue())).append('"');
            }
            if (local.equals("svg") && cleanAttributes.keySet().stream().noneMatch(key -> key.equals("xmlns"))) {
                output.append(" xmlns=\"http://www.w3.org/2000/svg\"");
            }
            if (closeImmediately) {
                output.append("/>");
                if (stack.isEmpty() && local.equals("svg")) {
                    rootClosed = true;
                }
            } else {
                output.append('>');
                stack.push(new Frame(name, false));
            }
        }

        private Map<String, String> cleanAttributes(String element, Map<String, String> attributes) {
            Map<String, String> clean = new LinkedHashMap<>();
            for (Map.Entry<String, String> entry : attributes.entrySet()) {
                String attr = entry.getKey();
                String value = entry.getValue();
                String lower = attr.toLowerCase(Locale.ROOT);
                String localAttr = localName(lower);

                if (lower.startsWith("on")) {
                    warnings.add("Из SVG удалён обработчик события «" + attr + "»");
                    continue;
                }
                if (localAttr.equals("href") || lower.equals("src")) {
                    String trimmed = value.trim();
                    boolean fragment = trimmed.startsWith("#");
                    boolean dataImage = element.equals("image") && SAFE_DATA_IMAGE.matcher(trimmed).matches();
                    if (!fragment && !dataImage) {
                        warnings.add("Из SVG удалена внешняя ссылка в атрибуте «" + attr + "»");
                        continue;
                    }
                }
                if (lower.equals("style") && DANGEROUS_STYLE.matcher(value).find()) {
                    warnings.add("Из SVG удалён небезопасный стиль");
                    continue;
                }
                if (value.toLowerCase(Locale.ROOT).replaceAll("\\s", "").contains("javascript:")) {
                    warnings.add("Из SVG удалён атрибут «" + attr + "» со ссылкой javascript");
                    continue;
                }
                clean.put(attr, value);
            }
            return clean;
        }

        private void appendText(String text, boolean style) {
            if (text.isEmpty()) {
                return;
            }
            String decoded = decodeEntities(text);
            if (style && DANGEROUS_STYLE.matcher(decoded).find()) {
                warnings.add("Из SVG удалено небезопасное содержимое стилей");
                return;
            }
            output.append(escapeText(decoded));
        }
    }

    private static boolean isNameChar(char c) {
        return Character.isLetterOrDigit(c) || c == ':' || c == '-' || c == '_' || c == '.';
    }

    private static boolean isValidName(String name) {
        if (name.isEmpty()) {
            return false;
        }
        char first = name.charAt(0);
        if (!(Character.isLetter(first) || first == '_' || first == ':')) {
            return false;
        }
        for (int i = 1; i < name.length(); i++) {
            if (!isNameChar(name.charAt(i))) {
                return false;
            }
        }
        return true;
    }

    private static String localName(String name) {
        int colon = name.indexOf(':');
        String local = colon >= 0 ? name.substring(colon + 1) : name;
        return local.toLowerCase(Locale.ROOT);
    }

    static String decodeEntities(String value) {
        if (value.indexOf('&') < 0) {
            return value;
        }
        StringBuilder result = new StringBuilder(value.length());
        int i = 0;
        while (i < value.length()) {
            char c = value.charAt(i);
            if (c != '&') {
                result.append(c);
                i++;
                continue;
            }
            int semicolon = value.indexOf(';', i + 1);
            if (semicolon < 0 || semicolon - i > 12) {
                result.append("&");
                i++;
                continue;
            }
            String entity = value.substring(i + 1, semicolon);
            String decoded = switch (entity) {
                case "amp" -> "&";
                case "lt" -> "<";
                case "gt" -> ">";
                case "quot" -> "\"";
                case "apos" -> "'";
                case "nbsp" -> "\u00A0";
                default -> decodeNumeric(entity);
            };
            if (decoded == null) {
                result.append('&').append(entity).append(';');
            } else {
                result.append(decoded);
            }
            i = semicolon + 1;
        }
        return result.toString();
    }

    private static String decodeNumeric(String entity) {
        try {
            int code;
            if (entity.startsWith("#x") || entity.startsWith("#X")) {
                code = Integer.parseInt(entity.substring(2), 16);
            } else if (entity.startsWith("#")) {
                code = Integer.parseInt(entity.substring(1));
            } else {
                return null;
            }
            if (!Character.isValidCodePoint(code) || code == 0) {
                return "";
            }
            return new String(Character.toChars(code));
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private static String escapeText(String value) {
        StringBuilder result = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '&' -> result.append("&amp;");
                case '<' -> result.append("&lt;");
                case '>' -> result.append("&gt;");
                default -> {
                    if (isAllowedXmlChar(c)) {
                        result.append(c);
                    }
                }
            }
        }
        return result.toString();
    }

    private static String escapeAttribute(String value) {
        StringBuilder result = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '&' -> result.append("&amp;");
                case '<' -> result.append("&lt;");
                case '"' -> result.append("&quot;");
                case '\n' -> result.append("&#10;");
                case '\r' -> result.append("&#13;");
                case '\t' -> result.append("&#9;");
                default -> {
                    if (isAllowedXmlChar(c)) {
                        result.append(c);
                    }
                }
            }
        }
        return result.toString();
    }

    private static boolean isAllowedXmlChar(char c) {
        return c == 0x9 || c == 0xA || c == 0xD || (c >= 0x20 && c <= 0xD7FF) || (c >= 0xE000 && c <= 0xFFFD)
                || Character.isSurrogate(c);
    }
}
