package com.aquasense.translation.application;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

public final class TranslationExceptions {

    private TranslationExceptions() {
    }

    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public static class InvalidTranslationLanguageException extends RuntimeException {
        public InvalidTranslationLanguageException(String language) {
            super("Unsupported language: " + language);
        }
    }

    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public static class DisabledTranslationLanguageException extends RuntimeException {
        public DisabledTranslationLanguageException(String language) {
            super("Language is not enabled: " + language);
        }
    }
}
