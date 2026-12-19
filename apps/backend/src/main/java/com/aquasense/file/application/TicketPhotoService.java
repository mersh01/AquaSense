package com.aquasense.file.application;

import com.aquasense.file.api.TicketPhotoApi;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.UUID;

@Service
@PreAuthorize("isAuthenticated()")
public class TicketPhotoService implements TicketPhotoApi {

    private final StoredFileManagementService files;

    public TicketPhotoService(StoredFileManagementService files) {
        this.files = files;
    }

    @Override
    public UUID upload(MultipartFile photo) {
        return files.upload(photo).getId();
    }

    @Override
    public boolean matches(UUID photoId, MultipartFile photo) {
        var stored = files.get(photoId);
        if (photo.getSize() != stored.getSizeBytes()) {
            return false;
        }
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(photo.getBytes());
            return stored.getContentSha256().equals(HexFormat.of().formatHex(hash));
        } catch (IOException ex) {
            throw new InvalidFileUploadException("Failed to read upload");
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }

    @Override
    public Photo open(UUID photoId) {
        return new Photo(files.get(photoId).getContentType(), files.open(photoId));
    }
}
