package com.surnekev.ticketing.util;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;
import java.util.Set;

public final class TipsLinks {

    private static final String HOST = "tips.tips";
    private static final int MAX_LENGTH = 500;
    private static final String INVALID = "Укажите ссылку на вашу страницу оплаты tips.tips";
    private static final Set<String> PUBLIC_PAGES = Set.of("ru", "en", "business", "streamers", "login", "legal", "about");

    private TipsLinks() {
    }

    public static String normalize(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String value = raw.trim();
        if (!value.contains("://")) {
            value = "https://" + value;
        }
        URI uri;
        try {
            uri = new URI(value);
        } catch (URISyntaxException ex) {
            throw new IllegalArgumentException(INVALID);
        }
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
        boolean knownHost = host.equals(HOST) || host.endsWith("." + HOST);
        if (!(scheme.equals("https") || scheme.equals("http"))
                || !knownHost
                || uri.getRawUserInfo() != null
                || (uri.getPort() != -1 && uri.getPort() != 443)) {
            throw new IllegalArgumentException(INVALID);
        }
        String path = uri.getRawPath() == null ? "" : uri.getRawPath();
        String[] parts = path.replaceAll("^/+|/+$", "").split("/");
        boolean hasPage = false;
        for (String part : parts) {
            if (!part.isBlank() && !PUBLIC_PAGES.contains(part.toLowerCase(Locale.ROOT))) {
                hasPage = true;
                break;
            }
        }
        if (!hasPage) {
            throw new IllegalArgumentException(INVALID);
        }
        StringBuilder normalized = new StringBuilder("https://").append(host).append(path);
        if (uri.getRawQuery() != null) {
            normalized.append('?').append(uri.getRawQuery());
        }
        if (normalized.length() > MAX_LENGTH) {
            throw new IllegalArgumentException(INVALID);
        }
        return normalized.toString();
    }
}
