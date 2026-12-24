package com.taimoor.fileupload.dto;

import java.time.Instant;

/** A signed, time-limited download link minted for one file. */
public record DownloadLinkResponse(
        String fileId,
        String downloadUrl,
        Instant expiresAt) {
}
