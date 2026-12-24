package com.taimoor.fileupload.dto;

import com.taimoor.fileupload.model.StoredFile;
import java.time.Instant;

/** Public view of a stored file — no internal paths ever leak out. */
public record FileMetadataResponse(
        String id,
        String originalFilename,
        String contentType,
        long sizeBytes,
        long originalSizeBytes,
        boolean compressed,
        String sha256,
        Instant uploadedAt,
        long downloadCount,
        Integer width,
        Integer height,
        boolean hasThumbnail,
        String downloadUrl) {

    public static FileMetadataResponse of(StoredFile file, String downloadUrl) {
        return new FileMetadataResponse(
                file.getId(),
                file.getOriginalFilename(),
                file.getContentType(),
                file.getSizeBytes(),
                file.getOriginalSizeBytes(),
                file.isCompressed(),
                file.getSha256(),
                file.getUploadedAt(),
                file.getDownloadCount(),
                file.getWidth(),
                file.getHeight(),
                file.getThumbnailFilename() != null,
                downloadUrl);
    }
}
