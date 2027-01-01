package com.aquasense.identity.application;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

@ResponseStatus(HttpStatus.BAD_REQUEST)
public class InvalidPreferredLanguageException extends RuntimeException {

    public InvalidPreferredLanguageException(String language) {
        super("Unsupported language: " + language);
    }
}
