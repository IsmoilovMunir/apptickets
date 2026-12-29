package com.surnekev.ticketing.util;

import java.util.Locale;
import java.util.UUID;

public final class OrderNumbers {

    private static final char[] ALPHABET = "0123456789ABCDEFGHJKMNPQRSTVWXYZ".toCharArray();

    private OrderNumbers() {
    }

    public static String of(UUID id) {
        return id == null ? "—" : of(id.toString());
    }

    public static String of(String id) {
        if (id == null || id.isBlank()) {
            return "—";
        }
        String hex = id.replace("-", "").toLowerCase(Locale.ROOT);
        if (!hex.matches("[0-9a-f]{32}")) {
            return id.length() <= 8 ? id.toUpperCase(Locale.ROOT) : id.substring(0, 8).toUpperCase(Locale.ROOT);
        }
        long value = Long.parseLong(hex.substring(0, 10), 16);
        char[] raw = new char[8];
        for (int i = 7; i >= 0; i--) {
            raw[i] = ALPHABET[(int) (value % 32)];
            value /= 32;
        }
        return "AT-" + new String(raw, 0, 4) + "-" + new String(raw, 4, 4);
    }
}
