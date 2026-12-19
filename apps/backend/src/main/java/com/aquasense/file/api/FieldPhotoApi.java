package com.aquasense.file.api;

import org.springframework.core.io.Resource;

import java.util.UUID;

public interface FieldPhotoApi {

    void requireOwned(UUID fileId, UUID userId);

    /** Caller must first authorize review of the field record referencing this exact image. */
    Resource open(UUID fileId);
}
