package com.aquasense.file.application;

import com.aquasense.file.infrastructure.StoredFileEntity;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

@Component
@ConditionalOnProperty(name = "aquasense.storage.type", havingValue = "local", matchIfMissing = true)
public class LocalObjectStorageBackend implements ObjectStorageBackend {

    private final Path baseDirectory;

    public LocalObjectStorageBackend(LocalObjectStorageProperties properties) throws IOException {
        this.baseDirectory = properties.resolveBaseDirectory();
        Files.createDirectories(baseDirectory);
    }

    @Override
    public String backendCode() {
        return StoredFileEntity.BACKEND_LOCAL;
    }

    @Override
    public void putObject(String storageKey, String contentType, byte[] content) {
        try {
            Path target = baseDirectory.resolve(storageKey).normalize();
            if (!target.startsWith(baseDirectory)) {
                throw new IllegalArgumentException("Invalid storage key");
            }
            Files.createDirectories(target.getParent());
            Files.write(target, content);
        } catch (IOException ex) {
            throw new ObjectStorageException("Failed to store file", ex);
        }
    }

    @Override
    public InputStream openObject(String storageKey) {
        try {
            Path target = baseDirectory.resolve(storageKey).normalize();
            if (!target.startsWith(baseDirectory) || !Files.isRegularFile(target)) {
                throw new StoredFileNotFoundException();
            }
            return Files.newInputStream(target);
        } catch (IOException ex) {
            throw new ObjectStorageException("Failed to read file", ex);
        }
    }

}