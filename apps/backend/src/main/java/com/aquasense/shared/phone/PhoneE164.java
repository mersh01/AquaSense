package com.aquasense.shared.phone;

import java.util.regex.Pattern;

public final class PhoneE164 {

    private static final Pattern E164 = Pattern.compile("^\\+[1-9]\\d{7,14}$");

    private PhoneE164() {}

    public static String normalize(String raw) {
        if (raw == null) {
            throw new InvalidPhoneException();
        }
        String trimmed = raw.trim().replaceAll("[\\s()-]", "");
        if (trimmed.startsWith("00")) {
            trimmed = "+" + trimmed.substring(2);
        }
        if (!trimmed.startsWith("+")) {
            throw new InvalidPhoneException();
        }
        if (!E164.matcher(trimmed).matches()) {
            throw new InvalidPhoneException();
        }
        return trimmed;
    }
}