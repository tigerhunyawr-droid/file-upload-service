package com.taimoor.fileupload.service;

import com.taimoor.fileupload.config.FileUploadProperties;
import com.taimoor.fileupload.dto.DownloadLinkResponse;
import com.taimoor.fileupload.dto.FileMetadataResponse;
import com.taimoor.fileupload.dto.UploadResponse;
import com.taimoor.fileupload.exception.StoredFileNotFoundException;
import com.taimoor.fileupload.model.StoredFile;
import com.taimoor.fileupload.repository.StoredFileRepository;
import java.io.IOException;
import java.io.InputStream;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/**
 * Orchestrates an upload end to end: validate → store → compress images
 * and build a thumbnail → record metadata → mint a signed download link.
 * Files are stored under generated names; the original filename only ever
 * appears in metadata and in the download's Content-Disposition header.
 */
@Service
@Transactional
public class FileService {

    private final StoredFileRepository files;
    private final FileValidationService validation;
    private final FileStorageService storage;
    private final ImageProcessingService images;
    private final DownloadLinkService links;
    private final FileUploadProperties properties;

    public FileService(StoredFileRepository files,
                       FileValidationService validation,
                       FileStorageService storage,
                       ImageProcessingService images,
                       DownloadLinkService links,
                       FileUploadProperties properties) {
        this.files = files;
        this.validation = validation;
        this.storage = storage;
        this.images = images;
        this.links = links;
        this.properties = properties;
    }

    /** Validates, stores and indexes one uploaded file. */
    public UploadResponse upload(MultipartFile file) {
        validation.validate(file);
        String originalName = FileValidationService.sanitizeFilename(file.getOriginalFilename());
        String extension = FileValidationService.extensionOf(originalName);
        long originalSize = file.getSize();

        String storedName;
        String storedExtension = extension;
        Integer width = null;
        Integer height = null;
        String thumbnailName = null;

        if (FileValidationService.isImageExtension(extension)) {
            byte[] bytes = readBytes(file);
            // Only JPEG and PNG are recompressed: re-encoding a GIF would
            // destroy its animation, and the JDK cannot decode WebP at all.
            // Every image still gets a thumbnail when it can be decoded.
            boolean compressible = extension.equals("jpg") || extension.equals("jpeg")
                    || extension.equals("png");
            if (compressible) {
                ImageProcessingService.ProcessedImage compressed = images.compress(bytes, extension);
                if (compressed != null) {
                    // Store the compressed version instead of the original.
                    storedExtension = compressed.format();
                    storedName = storage.storeBytes(compressed.bytes(), storedExtension);
                    width = compressed.width();
                    height = compressed.height();
                } else {
                    storedName = storage.store(file, extension);
                }
            } else {
                storedName = storage.store(file, extension);
                int[] dimensions = images.dimensions(bytes);
                if (dimensions != null) {
                    width = dimensions[0];
                    height = dimensions[1];
                }
            }
            ImageProcessingService.ProcessedImage thumb = images.thumbnail(bytes);
            if (thumb != null) {
                thumbnailName = storage.storeBytes(thumb.bytes(), thumb.format());
            }
        } else {
            storedName = storage.store(file, extension);
        }

        long storedSize = storage.sizeOf(storedName);
        String sha256 = storage.sha256(storedName);
        StoredFile stored = new StoredFile(
                UUID.randomUUID().toString(), originalName, storedName,
                file.getContentType(), storedSize, originalSize, sha256, Instant.now());
        stored.setWidth(width);
        stored.setHeight(height);
        stored.setThumbnailFilename(thumbnailName);
        files.save(stored);

        long ttl = properties.getDownloadLinkTtlSeconds();
        String downloadUrl = links.createDownloadUrl(stored.getId(), ttl);
        return new UploadResponse(
                stored.getId(), stored.getOriginalFilename(), stored.getContentType(),
                stored.getSizeBytes(), stored.getOriginalSizeBytes(), stored.isCompressed(),
                Math.max(0, stored.getOriginalSizeBytes() - stored.getSizeBytes()),
                stored.getSha256(), stored.getUploadedAt(), stored.getWidth(), stored.getHeight(),
                thumbnailName != null, downloadUrl, Instant.now().plusSeconds(ttl));
    }

    /** One file's metadata, or 404. */
    @Transactional(readOnly = true)
    public FileMetadataResponse getMetadata(String fileId) {
        StoredFile stored = findOrThrow(fileId);
        return FileMetadataResponse.of(stored, links.createDownloadUrl(stored.getId()));
    }

    /** Newest uploads first, optionally filtered by content-type prefix. */
    @Transactional(readOnly = true)
    public Page<FileMetadataResponse> list(String contentTypePrefix, Pageable pageable) {
        Page<StoredFile> page = contentTypePrefix == null || contentTypePrefix.isBlank()
                ? files.findAll(pageable)
                : files.findByContentTypeStartingWith(contentTypePrefix, pageable);
        return page.map(f -> FileMetadataResponse.of(f, links.createDownloadUrl(f.getId())));
    }

    /** Mints a fresh signed download link for a file. */
    @Transactional(readOnly = true)
    public DownloadLinkResponse createDownloadLink(String fileId, Long ttlSeconds) {
        StoredFile stored = findOrThrow(fileId);
        long ttl = ttlSeconds == null ? properties.getDownloadLinkTtlSeconds() : ttlSeconds;
        ttl = Math.min(ttl, properties.getDownloadLinkMaxTtlSeconds());
        String url = links.createDownloadUrl(stored.getId(), ttl);
        return new DownloadLinkResponse(stored.getId(), url, Instant.now().plusSeconds(ttl));
    }

    /** Deletes the database row and every file on disk. */
    public void delete(String fileId) {
        StoredFile stored = findOrThrow(fileId);
        storage.delete(stored.getStoredFilename());
        storage.delete(stored.getThumbnailFilename());
        files.delete(stored);
    }

    /** Opens a file's bytes for download and counts the download. */
    public Download openForDownload(String fileId) {
        StoredFile stored = findOrThrow(fileId);
        stored.incrementDownloadCount();
        files.save(stored);
        return new Download(stored, storage.openStream(stored.getStoredFilename()));
    }

    /** Opens a file's thumbnail for download, or null when there is none. */
    @Transactional(readOnly = true)
    public Download openThumbnail(String fileId) {
        StoredFile stored = findOrThrow(fileId);
        if (stored.getThumbnailFilename() == null) {
            return null;
        }
        return new Download(stored, storage.openStream(stored.getThumbnailFilename()));
    }

    private StoredFile findOrThrow(String fileId) {
        return files.findById(fileId)
                .orElseThrow(() -> new StoredFileNotFoundException(fileId));
    }

    private byte[] readBytes(MultipartFile file) {
        try {
            return file.getBytes();
        } catch (IOException ex) {
            throw new IllegalStateException("Could not read uploaded file", ex);
        }
    }

    /** A stored file plus an open stream of its bytes. Caller closes the stream. */
    public record Download(StoredFile file, InputStream stream) {
    }
}
