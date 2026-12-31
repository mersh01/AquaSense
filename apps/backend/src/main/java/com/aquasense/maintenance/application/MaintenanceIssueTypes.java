package com.aquasense.maintenance.application;

import java.util.Locale;
import java.util.Set;

public final class MaintenanceIssueTypes {

    public static final Set<String> ALLOWED = Set.of(
            "LEAK",
            "LEAK_REPORT",
            "REPAIR",
            "FAULT",
            "INSPECTION",
            "METER_FAULT",
            "METER_CHECK",
            "METER_INSTALLATION",
            "METER_REPLACEMENT",
            "METER_READING",
            "RECONNECTION",
            "MAINTENANCE",
            "PREVENTIVE",
            "OTHER");

    private MaintenanceIssueTypes() {}

    public static String requireAllowed(String issueType) {
        if (issueType == null || issueType.isBlank()) {
            throw new InvalidMaintenanceIssueTypeException(issueType);
        }
        String normalized = issueType.trim().toUpperCase(Locale.ROOT);
        if (!ALLOWED.contains(normalized)) {
            throw new InvalidMaintenanceIssueTypeException(issueType);
        }
        return normalized;
    }
}
