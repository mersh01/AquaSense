package com.aquasense.helpdesk.application;

import java.util.Locale;
import java.util.Set;

public final class SupportTicketCategories {

    public static final Set<String> ALLOWED = Set.of("SERVICE", "BILLING", "TECHNICAL", "METER", "OTHER");

    private SupportTicketCategories() {}

    public static String requireAllowed(String category) {
        if (category == null || category.isBlank()) {
            throw new InvalidSupportTicketTargetException("Invalid support ticket category");
        }
        String normalized = category.trim().toUpperCase(Locale.ROOT);
        if (!ALLOWED.contains(normalized)) {
            throw new InvalidSupportTicketTargetException("Invalid support ticket category: " + category);
        }
        return normalized;
    }
}
