package com.aquasense.audit.application;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class AuditSecretRedactor {

    public static final String REDACTED = "[REDACTED]";

    private static final List<String> SENSITIVE_KEY_FRAGMENTS = List.of(
            "password",
            "secret",
            "token",
            "apikey",
            "api_key",
            "credential",
            "privatekey",
            "private_key",
            "authorization",
            "hmac");

    private AuditSecretRedactor() {}

    public static Map<String, Object> redact(Map<String, Object> input) {
        if (input == null || input.isEmpty()) {
            return Map.of();
        }
        Map<String, Object> result = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : input.entrySet()) {
            String key = entry.getKey();
            if (isSensitiveKey(key)) {
                result.put(key, REDACTED);
            } else {
                result.put(key, redactValue(entry.getValue()));
            }
        }
        return result;
    }

    @SuppressWarnings("unchecked")
    private static Object redactValue(Object value) {
        if (value instanceof Map<?, ?> map) {
            Map<String, Object> nested = new LinkedHashMap<>();
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                nested.put(String.valueOf(entry.getKey()), entry.getValue());
            }
            return redact(nested);
        }
        if (value instanceof List<?> list) {
            List<Object> redactedList = new ArrayList<>(list.size());
            for (Object item : list) {
                redactedList.add(redactValue(item));
            }
            return redactedList;
        }
        return value;
    }

    private static boolean isSensitiveKey(String key) {
        if (key == null) {
            return false;
        }
        String normalized = key.toLowerCase(Locale.ROOT);
        for (String fragment : SENSITIVE_KEY_FRAGMENTS) {
            if (normalized.contains(fragment)) {
                return true;
            }
        }
        return false;
    }
}
