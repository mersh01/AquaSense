package com.aquasense.file.application;

import com.aquasense.file.api.FileQueryApi;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Service
public class FileQueryService implements FileQueryApi {

    private final StoredFileManagementService storedFileManagementService;

    public FileQueryService(StoredFileManagementService storedFileManagementService) {
        this.storedFileManagementService = storedFileManagementService;
    }

    @Override
    public void assertReadableStorageUri(UUID tenantId, String storageUri) {
        storedFileManagementService.assertReadableStorageUri(tenantId, storageUri);
    }

    @Override
    public String toStorageUri(UUID fileId) {
        return storedFileManagementService.toStorageUri(fileId);
    }
}