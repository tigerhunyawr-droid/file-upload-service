package com.taimoor.fileupload.config;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * All upload behaviour lives in one place. Every value can be overridden
 * with environment variables in production — never hard-code limits here.
 *
 * <p>Extension whitelist: a file is accepted only when BOTH its extension
 * and its declared content type are on the list, and (for images and PDFs)
 * its first bytes match the format's magic signature. That blocks the
 * classic "rename evil.exe to cute.png" trick.
 */
@ConfigurationProperties(prefix = "fileupload")
public class FileUploadProperties {

    /** Directory where uploaded files are stored. Created on startup. */
    private String storageDir = "./uploads";

    /** Public base URL used when building download links. */
    private String baseUrl = "http://localhost:8080";

    /** Maximum size of a single uploaded file, in bytes (default 10 MB). */
    private long maxFileSize = 10L * 1024 * 1024;

    /** Extensions that may be uploaded (lowercase, no leading dot). */
    private List<String> allowedExtensions = List.of(
            "png", "jpg", "jpeg", "gif", "webp",
            "pdf", "txt", "csv", "md", "docx", "xlsx");

    /** Content types that may be uploaded. */
    private List<String> allowedContentTypes = List.of(
            "image/png", "image/jpeg", "image/gif", "image/webp",
            "application/pdf", "text/plain", "text/csv", "text/markdown",
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");

    /** Images are downscaled so the longest side is at most this many pixels. */
    private int imageMaxDimension = 1600;

    /** JPEG quality used when recompressing images (0.0 - 1.0). */
    private float jpegQuality = 0.8f;

    /** Longest side of generated thumbnails, in pixels. */
    private int thumbnailSize = 200;

    /** Default lifetime of a signed download link, in seconds (24 h). */
    private long downloadLinkTtlSeconds = 86_400;

    /** Maximum lifetime of a signed download link, in seconds (7 days). */
    private long downloadLinkMaxTtlSeconds = 7L * 86_400;

    /**
     * HMAC secret used to sign download links. The default is a development
     * placeholder only — set FILEUPLOAD_LINK_SECRET in production. Anyone
     * who knows the secret can mint download links, so treat it like a
     * password and rotate it if it ever leaks.
     */
    private String linkSecret = "dev-only-change-me-in-production";

    /** Upload rate limiting: max uploads per IP per minute. */
    private int rateLimitPerMinute = 20;

    /** Set false to disable the upload rate limiter (tests do this). */
    private boolean rateLimitEnabled = true;

    public String getStorageDir() {
        return storageDir;
    }

    public void setStorageDir(String storageDir) {
        this.storageDir = storageDir;
    }

    public String getBaseUrl() {
        return baseUrl;
    }

    public void setBaseUrl(String baseUrl) {
        this.baseUrl = baseUrl;
    }

    public long getMaxFileSize() {
        return maxFileSize;
    }

    public void setMaxFileSize(long maxFileSize) {
        this.maxFileSize = maxFileSize;
    }

    public List<String> getAllowedExtensions() {
        return allowedExtensions;
    }

    public void setAllowedExtensions(List<String> allowedExtensions) {
        this.allowedExtensions = allowedExtensions;
    }

    public List<String> getAllowedContentTypes() {
        return allowedContentTypes;
    }

    public void setAllowedContentTypes(List<String> allowedContentTypes) {
        this.allowedContentTypes = allowedContentTypes;
    }

    public int getImageMaxDimension() {
        return imageMaxDimension;
    }

    public void setImageMaxDimension(int imageMaxDimension) {
        this.imageMaxDimension = imageMaxDimension;
    }

    public float getJpegQuality() {
        return jpegQuality;
    }

    public void setJpegQuality(float jpegQuality) {
        this.jpegQuality = jpegQuality;
    }

    public int getThumbnailSize() {
        return thumbnailSize;
    }

    public void setThumbnailSize(int thumbnailSize) {
        this.thumbnailSize = thumbnailSize;
    }

    public long getDownloadLinkTtlSeconds() {
        return downloadLinkTtlSeconds;
    }

    public void setDownloadLinkTtlSeconds(long downloadLinkTtlSeconds) {
        this.downloadLinkTtlSeconds = downloadLinkTtlSeconds;
    }

    public long getDownloadLinkMaxTtlSeconds() {
        return downloadLinkMaxTtlSeconds;
    }

    public void setDownloadLinkMaxTtlSeconds(long downloadLinkMaxTtlSeconds) {
        this.downloadLinkMaxTtlSeconds = downloadLinkMaxTtlSeconds;
    }

    public String getLinkSecret() {
        return linkSecret;
    }

    public void setLinkSecret(String linkSecret) {
        this.linkSecret = linkSecret;
    }

    public int getRateLimitPerMinute() {
        return rateLimitPerMinute;
    }

    public void setRateLimitPerMinute(int rateLimitPerMinute) {
        this.rateLimitPerMinute = rateLimitPerMinute;
    }

    public boolean isRateLimitEnabled() {
        return rateLimitEnabled;
    }

    public void setRateLimitEnabled(boolean rateLimitEnabled) {
        this.rateLimitEnabled = rateLimitEnabled;
    }
}
