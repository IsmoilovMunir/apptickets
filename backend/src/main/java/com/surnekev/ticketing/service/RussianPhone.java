package com.surnekev.ticketing.service;

public final class RussianPhone {

    private RussianPhone() {
    }

    public static String normalize(String raw) {
        if (raw == null) {
            return null;
        }
        String digits = raw.replaceAll("\\D", "");
        if (digits.startsWith("8") && digits.length() == 11) {
            digits = "7" + digits.substring(1);
        }
        if (digits.length() == 10) {
            digits = "7" + digits;
        }
        if (!digits.matches("7\\d{10}")) {
            return null;
        }
        return "+" + digits;
    }
}
