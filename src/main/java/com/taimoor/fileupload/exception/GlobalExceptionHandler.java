package com.taimoor.fileupload.exception;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import java.net.URI;
import java.util.LinkedHashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

/**
 * One error shape for the whole API, following RFC 7807 (Problem Details).
 * Every error carries the same fields — {@code type}, {@code title},
 * {@code status}, {@code detail}, {@code instance} — so clients never have
 * to guess. Validation errors additionally list the offending fields.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(StoredFileNotFoundException.class)
    public ProblemDetail handleNotFound(StoredFileNotFoundException ex, HttpServletRequest request) {
        return problem(HttpStatus.NOT_FOUND, "File not found", ex.getMessage(), request);
    }

    @ExceptionHandler(DownloadLinkException.class)
    public ProblemDetail handleDownloadLink(DownloadLinkException ex, HttpServletRequest request) {
        if (ex.isExpired()) {
            return problem(HttpStatus.GONE, "Download link expired", ex.getMessage(), request);
        }
        return problem(HttpStatus.FORBIDDEN, "Invalid download link", ex.getMessage(), request);
    }

    @ExceptionHandler(InvalidFileException.class)
    public ProblemDetail handleInvalidFile(InvalidFileException ex, HttpServletRequest request) {
        if (ex.isTooLarge()) {
            return problem(HttpStatus.PAYLOAD_TOO_LARGE, "File too large", ex.getMessage(), request);
        }
        return problem(HttpStatus.BAD_REQUEST, "Invalid file", ex.getMessage(), request);
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ProblemDetail handleMaxUploadSize(MaxUploadSizeExceededException ex,
                                             HttpServletRequest request) {
        return problem(HttpStatus.PAYLOAD_TOO_LARGE, "File too large",
                "The uploaded file exceeds the configured maximum size.", request);
    }

    @ExceptionHandler(RateLimitExceededException.class)
    public ProblemDetail handleRateLimit(RateLimitExceededException ex, HttpServletRequest request) {
        return problem(HttpStatus.TOO_MANY_REQUESTS, "Too many uploads", ex.getMessage(), request);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ProblemDetail handleValidation(MethodArgumentNotValidException ex,
                                          HttpServletRequest request) {
        ProblemDetail detail = problem(HttpStatus.BAD_REQUEST,
                "Validation failed", "One or more fields are invalid.", request);
        Map<String, String> errors = new LinkedHashMap<>();
        ex.getBindingResult().getFieldErrors()
                .forEach(error -> errors.put(error.getField(), error.getDefaultMessage()));
        detail.setProperty("errors", errors);
        return detail;
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ProblemDetail handleConstraintViolation(ConstraintViolationException ex,
                                                   HttpServletRequest request) {
        Map<String, String> errors = new LinkedHashMap<>();
        ex.getConstraintViolations()
                .forEach(v -> errors.put(v.getPropertyPath().toString(), v.getMessage()));
        ProblemDetail detail = problem(HttpStatus.BAD_REQUEST,
                "Validation failed", "One or more parameters are invalid.", request);
        detail.setProperty("errors", errors);
        return detail;
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ProblemDetail handleTypeMismatch(MethodArgumentTypeMismatchException ex,
                                            HttpServletRequest request) {
        return problem(HttpStatus.BAD_REQUEST, "Invalid parameter",
                "Parameter '" + ex.getName() + "' has an invalid value: " + ex.getValue(), request);
    }

    @ExceptionHandler(org.springframework.web.servlet.resource.NoResourceFoundException.class)
    public ProblemDetail handleNoResource(
            org.springframework.web.servlet.resource.NoResourceFoundException ex,
            HttpServletRequest request) {
        return problem(HttpStatus.NOT_FOUND, "Resource not found",
                "No resource exists at '" + ex.getResourcePath() + "'.", request);
    }

    @ExceptionHandler(Exception.class)
    public ProblemDetail handleUnexpected(Exception ex, HttpServletRequest request) {
        // Log the full stack trace server-side; never leak it to the client.
        log.error("Unhandled error on {} {}", request.getMethod(), request.getRequestURI(), ex);
        return problem(HttpStatus.INTERNAL_SERVER_ERROR, "Internal server error",
                "Something went wrong. Please try again later.", request);
    }

    private ProblemDetail problem(HttpStatus status, String title, String detail,
                                  HttpServletRequest request) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setTitle(title);
        problem.setType(URI.create("https://github.com/tigerhunyawr-droid/file-upload-service#error-responses"));
        problem.setInstance(URI.create(request.getRequestURI()));
        return problem;
    }
}
