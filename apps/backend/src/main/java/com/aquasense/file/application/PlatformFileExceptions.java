package com.aquasense.file.application;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

@ResponseStatus(HttpStatus.NOT_FOUND)
class StoredFileNotFoundException extends RuntimeException {
    StoredFileNotFoundException() {
        super("File not found");
    }
}

@ResponseStatus(HttpStatus.BAD_REQUEST)
class InvalidFileUploadException extends RuntimeException {
    InvalidFileUploadException(String message) {
        super(message);
    }
}

@ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
class ObjectStorageException extends RuntimeException {
    ObjectStorageException(String message, Throwable cause) {
        super(message, cause);
    }
}