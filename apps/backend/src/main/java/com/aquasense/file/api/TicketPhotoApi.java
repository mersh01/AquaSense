package com.aquasense.file.api;

import org.springframework.core.io.Resource;
import org.springframework.web.multipart.MultipartFile;

import java.util.UUID;

/** Internal only: the caller must authorize the ticket and resolve photo IDs from its messages. */
public interface TicketPhotoApi {

    UUID upload(MultipartFile photo);

    boolean matches(UUID photoId, MultipartFile photo);

    Photo open(UUID photoId);

    record Photo(String contentType, Resource content) {}
}
