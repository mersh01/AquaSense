package com.aquasense.translation.application;

import com.aquasense.translation.application.TranslationExceptions.InvalidTranslationValueException;
import com.aquasense.translation.application.TranslationExceptions.UnknownTranslationKeyException;

import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class TranslationValueRules {

    private static final Pattern PLACEHOLDER = Pattern.compile("\\{([a-zA-Z][a-zA-Z0-9_]*)}");
    private static final Pattern HTML_TAG = Pattern.compile("(?i)<\\s*/?\\s*[a-z!][^>]*>");
    private static final Pattern LANGUAGE_CODE = Pattern.compile("^[a-z]{2}(-[a-z0-9]{2,8})?$");

    private TranslationValueRules() {
    }

    public static String requireLanguageCode(String code) {
        if (code == null || code.isBlank()) {
            throw new TranslationExceptions.InvalidTranslationLanguageException(code);
        }
        String normalized = code.trim().toLowerCase(Locale.ROOT);
        if (!LANGUAGE_CODE.matcher(normalized).matches()) {
            throw new TranslationExceptions.InvalidTranslationLanguageException(code);
        }
        return normalized;
    }

    public static String requireKnownKey(String key, Set<String> knownKeys) {
        if (key == null || key.isBlank() || !knownKeys.contains(key.trim())) {
            throw new UnknownTranslationKeyException(key);
        }
        return key.trim();
    }

    public static String requirePlainText(String value) {
        if (value == null) {
            throw new InvalidTranslationValueException("Translation value is required");
        }
        String trimmed = value.trim();
        if (trimmed.isEmpty()) {
            throw new InvalidTranslationValueException("Translation value is required");
        }
        if (HTML_TAG.matcher(trimmed).find() || trimmed.contains("<") || trimmed.contains(">")) {
            throw new InvalidTranslationValueException("Translations must be plain text");
        }
        return trimmed;
    }

    public static void requireMatchingPlaceholders(String source, String value) {
        Set<String> expected = placeholders(source);
        Set<String> actual = placeholders(value);
        if (!expected.equals(actual)) {
            throw new InvalidTranslationValueException(
                    "Translation placeholders must match the English source: " + expected);
        }
    }

    public static Set<String> placeholders(String text) {
        Set<String> found = new LinkedHashSet<>();
        if (text == null) {
            return found;
        }
        Matcher matcher = PLACEHOLDER.matcher(text);
        while (matcher.find()) {
            found.add(matcher.group(1));
        }
        return found;
    }
}
