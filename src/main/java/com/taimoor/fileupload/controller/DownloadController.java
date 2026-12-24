package com.taimoor.fileupload.controller;

import com.taimoor.fileupload.service.DownloadLinkService;
import com.taimoor.fileupload.service.FileService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.io.InputStream;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/**
 * Serves downloads through signed links only. The token is verified
 * (signature + expiry) before a single byte is read, and every successful
 * download is counted on the file's metadata.
 */
@RestController
@Tag(name = "Downloads", description = "Stream files through signed, time-limited links")
public class DownloadController {

    private final DownloadLinkService links;
    private final FileService fileService;

    public DownloadController(DownloadLinkService links, FileService fileService) {
        this.links = links;
        this.fileService = fileService;
    }

    @Operation(summary = "Download a file with a signed link",
            description = "The token is checked for a valid signature and expiry first. "
                    + "Expired links return 410, tampered links 403.")
    @GetMapping("/d/{token}")
    public ResponseEntity<InputStreamResource> download(@PathVariable String token) {
        String fileId = links.verifyToken(token);
        FileService.Download download = fileService.openForDownload(fileId);
        InputStream stream = download.stream();
        ContentDisposition disposition = ContentDisposition.attachment()
                .filename(download.file().getOriginalFilename())
                .build();
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(download.file().getContentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .contentLength(download.file().getSizeBytes())
                .body(new InputStreamResource(stream) {
                    @Override
                    public InputStream getInputStream() {
                        return stream;
                    }
                });
    }
}
