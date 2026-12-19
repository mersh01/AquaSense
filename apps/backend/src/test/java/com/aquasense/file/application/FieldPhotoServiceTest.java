package com.aquasense.file.application;

import com.aquasense.file.api.FieldPhotoApi;
import com.aquasense.file.infrastructure.StoredFileEntity;
import com.aquasense.file.infrastructure.StoredFileRepository;
import com.aquasense.shared.tenant.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class FieldPhotoServiceTest {
    private final StoredFileRepository files = mock(StoredFileRepository.class);
    private final ObjectStorageBackend storage = mock(ObjectStorageBackend.class);
    private final FieldPhotoApi photos = new StoredFileManagementService(files, storage, mock(StoredFileAccessContext.class));
    private final UUID tenant = UUID.randomUUID();
    private final UUID id = UUID.randomUUID();
    private final UUID uploader = UUID.randomUUID();
    private final StoredFileEntity image = new StoredFileEntity();

    @BeforeEach
    void setUp() {
        TenantContext.setTenantId(tenant);
        image.setId(id);
        image.setTenantId(tenant);
        image.setUploadedBy(uploader);
        image.setStorageKey(tenant + "/" + id);
        image.setContentType("image/jpeg");
        when(files.findByTenantIdAndId(tenant, id)).thenReturn(Optional.of(image));
    }

    @AfterEach
    void clear() {
        TenantContext.clear();
    }

    @Test
    void onlyAcceptsTheRecordedUploaderAndStreamsTheAuthorizedImage() throws IOException {
        photos.requireOwned(id, uploader);
        assertThatThrownBy(() -> photos.requireOwned(id, UUID.randomUUID()))
                .isInstanceOf(StoredFileNotFoundException.class);
        verifyNoInteractions(storage);
        byte[] bytes = {1, 2, 3};
        when(storage.openObject(image.getStorageKey())).thenReturn(new ByteArrayInputStream(bytes));
        try (var stream = photos.open(id).getInputStream()) {
            assertThat(stream.readAllBytes()).isEqualTo(bytes);
        }
    }

    @Test
    void rejectsUnsupportedFilesAndOtherTenantsBeforeObjectAccess() {
        image.setContentType("image/svg+xml");
        assertThatThrownBy(() -> photos.requireOwned(id, uploader)).isInstanceOf(StoredFileNotFoundException.class);
        assertThatThrownBy(() -> photos.open(id)).isInstanceOf(StoredFileNotFoundException.class);
        image.setContentType("image/png");
        TenantContext.setTenantId(UUID.randomUUID());
        assertThatThrownBy(() -> photos.requireOwned(id, uploader)).isInstanceOf(StoredFileNotFoundException.class);
        assertThatThrownBy(() -> photos.open(id)).isInstanceOf(StoredFileNotFoundException.class);
        verifyNoInteractions(storage);
    }
}
