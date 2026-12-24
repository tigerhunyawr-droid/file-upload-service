package com.taimoor.fileupload.dto;

import java.time.Instant;

/** Returned by POST /api/v1/files: what was stored, and how to fetch it. */
public record UploadResponse(
        String id,
        String originalFilename,
        String contentType,
        long sizeBytes,
        long originalSizeBytes,
        boolean compressed,
        long bytesSaved,
        String sha256,
        Instant uploadedAt,
        Integer width,
        Integer height,
        boolean hasThumbnail,
        String downloadUrl,
        Instant downloadUrlExpiresAt) {
}
