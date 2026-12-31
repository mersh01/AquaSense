package com.aquasense.identity.application;

import java.util.Locale;

public final class EmailAddresses {

    private EmailAddresses() {}

    public static String normalize(String email) {
        if (email == null) {
            return null;
        }
        String trimmed = email.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        return trimmed.toLowerCase(Locale.ROOT);
    }
}
