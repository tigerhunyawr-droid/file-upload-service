package com.taimoor.fileupload.exception;

/** Thrown when a file id has no matching stored file. Maps to 404. */
public class StoredFileNotFoundException extends RuntimeException {

    public StoredFileNotFoundException(String fileId) {
        super("No file found with id '" + fileId + "'.");
    }
}
