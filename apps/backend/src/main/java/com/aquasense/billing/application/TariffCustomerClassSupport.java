package com.aquasense.billing.application;

final class TariffCustomerClassSupport {

    private TariffCustomerClassSupport() {}

    static String normalize(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        if (trimmed.length() > 50) {
            throw new InvalidTariffException("customerClass must be at most 50 characters");
        }
        return trimmed.toUpperCase();
    }
}