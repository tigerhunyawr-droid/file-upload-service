package com.taimoor.fileupload.exception;

/** Thrown when an upload fails validation. Maps to 400 (or 413 for size). */
public class InvalidFileException extends RuntimeException {

    private final boolean tooLarge;

    public InvalidFileException(String message) {
        super(message);
        this.tooLarge = false;
    }

    public InvalidFileException(String message, boolean tooLarge) {
        super(message);
        this.tooLarge = tooLarge;
    }

    /** True when the file was rejected for exceeding the size limit. */
    public boolean isTooLarge() {
        return tooLarge;
    }
}
