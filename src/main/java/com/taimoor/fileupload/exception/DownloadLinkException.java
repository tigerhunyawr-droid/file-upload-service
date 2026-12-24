package com.taimoor.fileupload.exception;

/** Thrown when a signed download link is invalid, tampered or expired. */
public class DownloadLinkException extends RuntimeException {

    private final boolean expired;

    public DownloadLinkException(String message, boolean expired) {
        super(message);
        this.expired = expired;
    }

    /** True when the link was well-formed but past its expiry. */
    public boolean isExpired() {
        return expired;
    }
}
