package com.aquasense.file.application;

import java.io.InputStream;

public interface ObjectStorageBackend {

    String backendCode();

    void putObject(String storageKey, String contentType, byte[] content);

    InputStream openObject(String storageKey);
}