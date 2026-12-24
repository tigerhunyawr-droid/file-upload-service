package com.taimoor.fileupload.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/**
 * One row per uploaded file. The file itself lives on disk under a
 * generated name — the original filename is metadata only, never a path,
 * so a hostile filename can never escape the storage directory.
 */
@Entity
@Table(name = "stored_files")
public class StoredFile {

    @Id
    @Column(length = 36)
    private String id;

    /** Filename as the uploader sent it (sanitised for display/download). */
    @Column(nullable = false, length = 255)
    private String originalFilename;

    /** Generated name on disk: UUID + validated extension. */
    @Column(nullable = false, length = 255, unique = true)
    private String storedFilename;

    /** Generated thumbnail name on disk, or null when the file has none. */
    @Column(length = 255)
    private String thumbnailFilename;

    @Column(nullable = false, length = 127)
    private String contentType;

    /** Size of the file as stored on disk, in bytes. */
    @Column(nullable = false)
    private long sizeBytes;

    /** Size the uploader sent, before compression, in bytes. */
    @Column(nullable = false)
    private long originalSizeBytes;

    /** SHA-256 of the stored bytes, hex-encoded. */
    @Column(nullable = false, length = 64)
    private String sha256;

    @Column(nullable = false)
    private Instant uploadedAt;

    /** Number of successful downloads through a signed link. */
    @Column(nullable = false)
    private long downloadCount;

    /** Image width in pixels, or null for non-images. */
    private Integer width;

    /** Image height in pixels, or null for non-images. */
    private Integer height;

    protected StoredFile() {
    }

    public StoredFile(String id, String originalFilename, String storedFilename,
                      String contentType, long sizeBytes, long originalSizeBytes,
                      String sha256, Instant uploadedAt) {
        this.id = id;
        this.originalFilename = originalFilename;
        this.storedFilename = storedFilename;
        this.contentType = contentType;
        this.sizeBytes = sizeBytes;
        this.originalSizeBytes = originalSizeBytes;
        this.sha256 = sha256;
        this.uploadedAt = uploadedAt;
        this.downloadCount = 0;
    }

    public String getId() {
        return id;
    }

    public String getOriginalFilename() {
        return originalFilename;
    }

    public String getStoredFilename() {
        return storedFilename;
    }

    public void setStoredFilename(String storedFilename) {
        this.storedFilename = storedFilename;
    }

    public String getThumbnailFilename() {
        return thumbnailFilename;
    }

    public void setThumbnailFilename(String thumbnailFilename) {
        this.thumbnailFilename = thumbnailFilename;
    }

    public String getContentType() {
        return contentType;
    }

    public long getSizeBytes() {
        return sizeBytes;
    }

    public void setSizeBytes(long sizeBytes) {
        this.sizeBytes = sizeBytes;
    }

    public long getOriginalSizeBytes() {
        return originalSizeBytes;
    }

    public String getSha256() {
        return sha256;
    }

    public Instant getUploadedAt() {
        return uploadedAt;
    }

    public long getDownloadCount() {
        return downloadCount;
    }

    public void incrementDownloadCount() {
        this.downloadCount++;
    }

    public Integer getWidth() {
        return width;
    }

    public void setWidth(Integer width) {
        this.width = width;
    }

    public Integer getHeight() {
        return height;
    }

    public void setHeight(Integer height) {
        this.height = height;
    }

    /** True when the stored file is a compressed version of the upload. */
    public boolean isCompressed() {
        return sizeBytes < originalSizeBytes;
    }
}
