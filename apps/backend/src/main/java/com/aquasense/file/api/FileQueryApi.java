package com.aquasense.file.api;

import java.util.UUID;

public interface FileQueryApi {

    void assertReadableStorageUri(UUID tenantId, String storageUri);

    String toStorageUri(UUID fileId);
}