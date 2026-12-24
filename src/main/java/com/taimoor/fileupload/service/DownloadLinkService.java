package com.taimoor.fileupload.service;

import com.taimoor.fileupload.config.FileUploadProperties;
import com.taimoor.fileupload.exception.DownloadLinkException;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.Base64;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Service;

/**
 * Signed, time-limited download links. A token is
 * {@code <base64url(fileId)>.<expiryEpochSeconds>.<base64url(HMAC-SHA256>},
 * where the HMAC covers {@code fileId + "." + expiry} with the configured
 * secret. Anyone can see the link, but nobody can forge or extend one
 * without the secret — and a stolen link stops working at its expiry.
 */
@Service
public class DownloadLinkService {

    private static final String HMAC_ALGORITHM = "HmacSHA256";

    private final FileUploadProperties properties;

    public DownloadLinkService(FileUploadProperties properties) {
        this.properties = properties;
    }

    /** Mints a signed token for a file, valid for {@code ttlSeconds}. */
    public String createToken(String fileId, long ttlSeconds) {
        long expiry = Instant.now().getEpochSecond() + ttlSeconds;
        String payload = fileId + "." + expiry;
        String signature = sign(payload);
        return base64Url(fileId) + "." + expiry + "." + signature;
    }

    /** Full download URL for a file, with the default TTL. */
    public String createDownloadUrl(String fileId) {
        return createDownloadUrl(fileId, properties.getDownloadLinkTtlSeconds());
    }

    /** Full download URL for a file, with a custom TTL (capped at the max). */
    public String createDownloadUrl(String fileId, long ttlSeconds) {
        long ttl = Math.min(ttlSeconds, properties.getDownloadLinkMaxTtlSeconds());
        String token = createToken(fileId, ttl);
        return properties.getBaseUrl() + "/d/" + token;
    }

    /** Validates a token and returns the file id it was minted for. */
    public String verifyToken(String token) {
        if (token == null || token.isBlank()) {
            throw new DownloadLinkException("Download link is missing.", false);
        }
        String[] parts = token.split("\\.");
        if (parts.length != 3) {
            throw new DownloadLinkException("Download link is malformed.", false);
        }
        String fileId = decodeBase64Url(parts[0]);
        if (fileId == null) {
            throw new DownloadLinkException("Download link is malformed.", false);
        }
        long expiry;
        try {
            expiry = Long.parseLong(parts[1]);
        } catch (NumberFormatException ex) {
            throw new DownloadLinkException("Download link is malformed.", false);
        }
        if (Instant.now().getEpochSecond() > expiry) {
            throw new DownloadLinkException(
                    "This download link expired on " + Instant.ofEpochSecond(expiry) + ".", true);
        }
        String expected = sign(fileId + "." + expiry);
        if (!MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8),
                parts[2].getBytes(StandardCharsets.UTF_8))) {
            throw new DownloadLinkException(
                    "Download link signature does not match — the link was tampered with.", false);
        }
        return fileId;
    }

    private String sign(String payload) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(
                    properties.getLinkSecret().getBytes(StandardCharsets.UTF_8), HMAC_ALGORITHM));
            byte[] signature = mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(signature);
        } catch (NoSuchAlgorithmException | InvalidKeyException ex) {
            throw new IllegalStateException("Could not sign download link", ex);
        }
    }

    private static String base64Url(String value) {
        return Base64.getUrlEncoder().withoutPadding()
                .encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }

    private static String decodeBase64Url(String value) {
        try {
            return new String(Base64.getUrlDecoder().decode(value), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }
}
