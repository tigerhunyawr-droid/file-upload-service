package com.taimoor.fileupload.exception;

/** Thrown by the upload rate limiter. Maps to 429. */
public class RateLimitExceededException extends RuntimeException {

    public RateLimitExceededException(String message) {
        super(message);
    }
}
