package com.taimoor.fileupload.config;

import com.taimoor.fileupload.config.FileUploadProperties;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Upload rate limiting: a fixed-window counter per client IP, applied to
 * POST /api/v1/files only. In-memory and per-instance — good enough for a
 * single-node service; a distributed deployment would move this to Redis.
 * The limit is generous (20 uploads/minute by default) so real users never
 * notice it, but a runaway script hits 429 quickly.
 *
 * <p>The filter writes its own 429 response in the same RFC 7807 shape as
 * the rest of the API: exceptions thrown here never reach the controller
 * advice, so throwing would surface as a plain 500 instead.
 */
@Component
@Order(1)
public class UploadRateLimitFilter extends OncePerRequestFilter {

    private final FileUploadProperties properties;
    private final ConcurrentMap<String, Deque<Long>> requestsByIp = new ConcurrentHashMap<>();

    public UploadRateLimitFilter(FileUploadProperties properties) {
        this.properties = properties;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !properties.isRateLimitEnabled()
                || !"POST".equalsIgnoreCase(request.getMethod())
                || !"/api/v1/files".equals(request.getRequestURI());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        String clientIp = clientIp(request);
        long nowSeconds = Instant.now().getEpochSecond();
        Deque<Long> timestamps = requestsByIp.computeIfAbsent(clientIp, k -> new ArrayDeque<>());
        synchronized (timestamps) {
            while (!timestamps.isEmpty() && timestamps.peekFirst() <= nowSeconds - 60) {
                timestamps.pollFirst();
            }
            if (timestamps.size() >= properties.getRateLimitPerMinute()) {
                writeTooManyRequests(request, response, clientIp);
                return;
            }
            timestamps.addLast(nowSeconds);
        }
        chain.doFilter(request, response);
    }

    private void writeTooManyRequests(HttpServletRequest request, HttpServletResponse response,
                                      String clientIp) throws IOException {
        String body = "{\"type\":\"https://github.com/tigerhunyawr-droid/file-upload-service#error-responses\","
                + "\"title\":\"Too many uploads\","
                + "\"status\":429,"
                + "\"detail\":\"Too many uploads from " + clientIp + " — at most "
                + properties.getRateLimitPerMinute() + " uploads per minute are allowed.\","
                + "\"instance\":\"" + request.getRequestURI() + "\"}";
        response.setStatus(429); // HttpStatus.TOO_MANY_REQUESTS
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write(body);
    }

    private String clientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
