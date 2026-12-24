package com.taimoor.fileupload.controller;

import com.taimoor.fileupload.dto.DownloadLinkResponse;
import com.taimoor.fileupload.dto.FileMetadataResponse;
import com.taimoor.fileupload.dto.UploadResponse;
import com.taimoor.fileupload.service.FileService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.io.IOException;
import java.io.InputStream;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * File management API: upload, list, inspect, mint download links, fetch
 * thumbnails, delete. Raw file bytes are never served from here — downloads
 * go through the signed links on {@code /d/{token}} instead, so a file id
 * alone is never enough to download anything.
 */
@RestController
@RequestMapping("/api/v1/files")
@Validated
@Tag(name = "Files", description = "Upload, list and manage stored files")
public class FileController {

    private final FileService fileService;

    public FileController(FileService fileService) {
        this.fileService = fileService;
    }

    @Operation(summary = "Upload one file",
            description = "Validates type, size and content, compresses images and returns "
                    + "metadata plus a signed download link valid for 24 hours by default.")
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<UploadResponse> upload(
            @Parameter(description = "The file to upload (max 10 MB by default)")
            @RequestParam("file") MultipartFile file) {
        return ResponseEntity.status(HttpStatus.CREATED).body(fileService.upload(file));
    }

    @Operation(summary = "List uploaded files, newest first")
    @GetMapping
    public Page<FileMetadataResponse> list(
            @Parameter(description = "Filter by content-type prefix, e.g. image/")
            @RequestParam(required = false) String contentType,
            @Parameter(description = "Page number, 0-based")
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @Parameter(description = "Page size, 1-100")
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "uploadedAt"));
        return fileService.list(contentType, pageable);
    }

    @Operation(summary = "Get one file's metadata")
    @GetMapping("/{id}")
    public FileMetadataResponse get(@PathVariable String id) {
        return fileService.getMetadata(id);
    }

    @Operation(summary = "Mint a fresh signed download link",
            description = "The link is valid for ttlSeconds (default 24 h, max 7 days).")
    @PostMapping("/{id}/download-link")
    public DownloadLinkResponse downloadLink(
            @PathVariable String id,
            @Parameter(description = "Link lifetime in seconds")
            @RequestParam(required = false) Long ttlSeconds) {
        return fileService.createDownloadLink(id, ttlSeconds);
    }

    @Operation(summary = "Download a file's thumbnail",
            description = "Returns the generated thumbnail image, or 404 when the file "
                    + "is not an image.")
    @GetMapping("/{id}/thumbnail")
    public ResponseEntity<byte[]> thumbnail(@PathVariable String id) throws IOException {
        FileService.Download download = fileService.openThumbnail(id);
        if (download == null) {
            return ResponseEntity.notFound().build();
        }
        // Thumbnails are tiny (longest side 200 px), so reading them fully is
        // fine — and it gives an exact Content-Length, unlike streaming.
        byte[] bytes;
        try (InputStream in = download.stream()) {
            bytes = in.readAllBytes();
        }
        return ResponseEntity.ok()
                .contentType(MediaType.IMAGE_JPEG)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"thumbnail-" + id + ".jpg\"")
                .contentLength(bytes.length)
                .body(bytes);
    }

    @Operation(summary = "Delete a file and its bytes from disk")
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable String id) {
        fileService.delete(id);
        return ResponseEntity.noContent().build();
    }
}
