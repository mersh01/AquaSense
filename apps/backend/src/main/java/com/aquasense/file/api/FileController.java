package com.aquasense.file.api;

import com.aquasense.file.application.StoredFileManagementService;
import com.aquasense.file.infrastructure.StoredFileEntity;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/files")
public class FileController {

    private final StoredFileManagementService storedFileManagementService;

    public FileController(StoredFileManagementService storedFileManagementService) {
        this.storedFileManagementService = storedFileManagementService;
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"file.upload\")")
    FileMetadataResponse upload(@RequestParam("file") MultipartFile file) {
        return FileMetadataResponse.from(storedFileManagementService.upload(file));
    }

    @GetMapping("/{fileId}")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"file.read\")")
    FileMetadataResponse metadata(@PathVariable UUID fileId) {
        return FileMetadataResponse.from(storedFileManagementService.get(fileId));
    }

    @GetMapping("/{fileId}/download")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"file.read\")")
    ResponseEntity<InputStreamResource> download(@PathVariable UUID fileId) {
        StoredFileManagementService.FileDownload download = storedFileManagementService.openDownload(fileId);
        return ResponseEntity.ok()
                .header(
                        HttpHeaders.CONTENT_DISPOSITION,
                        "inline; filename=\"" + download.filename() + "\"")
                .contentType(MediaType.parseMediaType(download.contentType()))
                .body(new InputStreamResource(download.content()));
    }

    public record FileMetadataResponse(
            UUID id,
            String storageUri,
            String originalFilename,
            String contentType,
            long sizeBytes,
            String contentSha256) {

        static FileMetadataResponse from(StoredFileEntity entity) {
            return new FileMetadataResponse(
                    entity.getId(),
                    StoredFileManagementService.STORAGE_URI_PREFIX + entity.getId(),
                    entity.getOriginalFilename(),
                    entity.getContentType(),
                    entity.getSizeBytes(),
                    entity.getContentSha256());
        }
    }
}