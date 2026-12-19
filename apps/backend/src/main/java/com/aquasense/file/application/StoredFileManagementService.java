package com.aquasense.file.application;

import com.aquasense.file.api.FieldPhotoApi;
import com.aquasense.file.infrastructure.StoredFileEntity;
import com.aquasense.file.infrastructure.StoredFileRepository;
import com.aquasense.shared.tenant.TenantContext;
import org.springframework.core.io.InputStreamResource;
import org.springframework.core.io.Resource;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

@Service
public class StoredFileManagementService implements FieldPhotoApi {

    public static final String STORAGE_URI_PREFIX = "aquasense-file://";

    private static final long MAX_BYTES = 10 * 1024 * 1024;
    private static final Set<String> ALLOWED_CONTENT_TYPES =
            Set.of("image/jpeg", "image/png", "image/webp");

    private final StoredFileRepository storedFileRepository;
    private final ObjectStorageBackend objectStorageBackend;
    private final StoredFileAccessContext storedFileAccessContext;

    public StoredFileManagementService(
            StoredFileRepository storedFileRepository,
            ObjectStorageBackend objectStorageBackend,
            StoredFileAccessContext storedFileAccessContext) {
        this.storedFileRepository = storedFileRepository;
        this.objectStorageBackend = objectStorageBackend;
        this.storedFileAccessContext = storedFileAccessContext;
    }

    @Transactional
    public StoredFileEntity upload(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new InvalidFileUploadException("File is required");
        }
        if (file.getSize() > MAX_BYTES) {
            throw new InvalidFileUploadException("File exceeds maximum size of 10 MB");
        }
        String contentType = normalizeContentType(file.getContentType());
        if (!ALLOWED_CONTENT_TYPES.contains(contentType)) {
            throw new InvalidFileUploadException("Unsupported content type: " + contentType);
        }
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException ex) {
            throw new InvalidFileUploadException("Failed to read upload");
        }
        validateImageMagic(bytes, contentType);

        UUID tenantId = TenantContext.requireTenantId();
        UUID userId = storedFileAccessContext.requireUserId(tenantId);
        UUID fileId = UUID.randomUUID();
        String storageKey = tenantId + "/" + fileId;
        objectStorageBackend.putObject(storageKey, contentType, bytes);

        StoredFileEntity entity = new StoredFileEntity();
        entity.setId(fileId);
        entity.setTenantId(tenantId);
        entity.setOriginalFilename(sanitizeFilename(file.getOriginalFilename()));
        entity.setContentType(contentType);
        entity.setSizeBytes(bytes.length);
        entity.setContentSha256(sha256(bytes));
        entity.setStorageBackend(objectStorageBackend.backendCode());
        entity.setStorageKey(storageKey);
        entity.setUploadedBy(userId);
        return storedFileRepository.save(entity);
    }

    @Transactional(readOnly = true)
    public StoredFileEntity get(UUID fileId) {
        return requireFile(fileId);
    }

    @Transactional(readOnly = true)
    public FileDownload openDownload(UUID fileId) {
        StoredFileEntity entity = requireFile(fileId);
        InputStream stream = objectStorageBackend.openObject(entity.getStorageKey());
        return new FileDownload(entity.getContentType(), entity.getOriginalFilename(), stream);
    }

    @Override
    @PreAuthorize("isAuthenticated()")
    @Transactional(readOnly = true)
    public void requireOwned(UUID fileId, UUID userId) {
        StoredFileEntity image = requireImage(fileId);
        if (userId == null || !userId.equals(image.getUploadedBy())) {
            throw new StoredFileNotFoundException();
        }
    }

    @Override
    @PreAuthorize("isAuthenticated()")
    @Transactional(readOnly = true)
    public Resource open(UUID fileId) {
        StoredFileEntity image = requireImage(fileId);
        return new InputStreamResource(objectStorageBackend.openObject(image.getStorageKey()));
    }

    private StoredFileEntity requireImage(UUID fileId) {
        StoredFileEntity image = requireFile(fileId);
        if (!TenantContext.requireTenantId().equals(image.getTenantId())
                || image.getContentType() == null || !ALLOWED_CONTENT_TYPES.contains(image.getContentType())) {
            throw new StoredFileNotFoundException();
        }
        return image;
    }

    @Transactional(readOnly = true)
    public void assertReadableStorageUri(UUID tenantId, String storageUri) {
        UUID fileId = parseStorageUri(storageUri);
        StoredFileEntity file = storedFileRepository
                .findByTenantIdAndId(tenantId, fileId)
                .orElseThrow(StoredFileNotFoundException::new);
        if (!tenantId.equals(file.getTenantId())) {
            throw new StoredFileNotFoundException();
        }
    }

    public String toStorageUri(UUID fileId) {
        return STORAGE_URI_PREFIX + fileId;
    }

    public UUID parseStorageUri(String storageUri) {
        if (storageUri == null || !storageUri.startsWith(STORAGE_URI_PREFIX)) {
            throw new InvalidFileUploadException("Invalid file storage URI");
        }
        try {
            return UUID.fromString(storageUri.substring(STORAGE_URI_PREFIX.length()));
        } catch (IllegalArgumentException ex) {
            throw new InvalidFileUploadException("Invalid file storage URI");
        }
    }

    private StoredFileEntity requireFile(UUID fileId) {
        UUID tenantId = TenantContext.requireTenantId();
        return storedFileRepository
                .findByTenantIdAndId(tenantId, fileId)
                .orElseThrow(StoredFileNotFoundException::new);
    }

    private static String normalizeContentType(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new InvalidFileUploadException("Content type is required");
        }
        return raw.toLowerCase(Locale.ROOT).split(";")[0].trim();
    }

    private static String sanitizeFilename(String name) {
        if (name == null || name.isBlank()) {
            return "upload.bin";
        }
        String trimmed = name.replace('\\', '/');
        int slash = trimmed.lastIndexOf('/');
        if (slash >= 0) {
            trimmed = trimmed.substring(slash + 1);
        }
        if (trimmed.length() > 200) {
            return trimmed.substring(trimmed.length() - 200);
        }
        return trimmed;
    }

    private static void validateImageMagic(byte[] bytes, String contentType) {
        if (bytes.length < 12) {
            throw new InvalidFileUploadException("File content is too short");
        }
        boolean valid = switch (contentType) {
            case "image/jpeg" -> bytes[0] == (byte) 0xff && bytes[1] == (byte) 0xd8;
            case "image/png" ->
                    bytes[0] == (byte) 0x89
                            && bytes[1] == 0x50
                            && bytes[2] == 0x4e
                            && bytes[3] == 0x47;
            case "image/webp" ->
                    bytes[0] == 'R'
                            && bytes[1] == 'I'
                            && bytes[2] == 'F'
                            && bytes[3] == 'F'
                            && bytes[8] == 'W'
                            && bytes[9] == 'E'
                            && bytes[10] == 'B'
                            && bytes[11] == 'P';
            default -> false;
        };
        if (!valid) {
            throw new InvalidFileUploadException("File content does not match declared image type");
        }
    }

    private static String sha256(byte[] bytes) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(bytes));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }

    public record FileDownload(String contentType, String filename, InputStream content) {}
}