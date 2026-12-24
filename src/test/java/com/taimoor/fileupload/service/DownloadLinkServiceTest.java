package com.taimoor.fileupload.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.taimoor.fileupload.config.FileUploadProperties;
import com.taimoor.fileupload.exception.DownloadLinkException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class DownloadLinkServiceTest {

    private FileUploadProperties properties;
    private DownloadLinkService links;

    @BeforeEach
    void setUp() {
        properties = new FileUploadProperties();
        properties.setBaseUrl("http://localhost:8080");
        properties.setLinkSecret("test-secret-for-unit-tests");
        properties.setDownloadLinkTtlSeconds(3600);
        properties.setDownloadLinkMaxTtlSeconds(604800);
        links = new DownloadLinkService(properties);
    }

    @Test
    void tokenRoundTripReturnsFileId() {
        String token = links.createToken("file-123", 3600);
        assertThat(links.verifyToken(token)).isEqualTo("file-123");
    }

    @Test
    void downloadUrlPointsAtDownloadEndpoint() {
        String url = links.createDownloadUrl("file-123");
        assertThat(url).startsWith("http://localhost:8080/d/");
        String token = url.substring("http://localhost:8080/d/".length());
        assertThat(links.verifyToken(token)).isEqualTo("file-123");
    }

    @Test
    void tamperedSignatureIsRejected() {
        String token = links.createToken("file-123", 3600);
        String[] parts = token.split("\\.");
        String tampered = parts[0] + "." + parts[1] + ".AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA";
        assertThatThrownBy(() -> links.verifyToken(tampered))
                .isInstanceOf(DownloadLinkException.class)
                .satisfies(ex -> assertThat(((DownloadLinkException) ex).isExpired()).isFalse())
                .hasMessageContaining("tampered");
    }

    @Test
    void tamperedFileIdIsRejected() {
        // Swap the file id inside a token minted for another file.
        String other = links.createToken("file-999", 3600);
        String[] otherParts = other.split("\\.");
        String token = links.createToken("file-123", 3600);
        String[] parts = token.split("\\.");
        String swapped = otherParts[0] + "." + parts[1] + "." + parts[2];
        assertThatThrownBy(() -> links.verifyToken(swapped))
                .isInstanceOf(DownloadLinkException.class);
    }

    @Test
    void expiredTokenIsRejectedAsExpired() {
        String token = links.createToken("file-123", -10); // already expired
        assertThatThrownBy(() -> links.verifyToken(token))
                .isInstanceOf(DownloadLinkException.class)
                .satisfies(ex -> assertThat(((DownloadLinkException) ex).isExpired()).isTrue())
                .hasMessageContaining("expired");
    }

    @Test
    void malformedTokensAreRejected() {
        assertThatThrownBy(() -> links.verifyToken("not-a-token"))
                .isInstanceOf(DownloadLinkException.class);
        assertThatThrownBy(() -> links.verifyToken("a.b"))
                .isInstanceOf(DownloadLinkException.class);
        assertThatThrownBy(() -> links.verifyToken("a.not-a-number.sig"))
                .isInstanceOf(DownloadLinkException.class);
        assertThatThrownBy(() -> links.verifyToken(null))
                .isInstanceOf(DownloadLinkException.class);
        assertThatThrownBy(() -> links.verifyToken("   "))
                .isInstanceOf(DownloadLinkException.class);
    }

    @Test
    void customTtlIsCappedAtMaximum() {
        String url = links.createDownloadUrl("file-123", 999_999_999L);
        String token = url.substring("http://localhost:8080/d/".length());
        long expiry = Long.parseLong(token.split("\\.")[1]);
        long now = java.time.Instant.now().getEpochSecond();
        // Expiry must be within the 7-day cap, not a billion seconds away.
        assertThat(expiry - now).isLessThanOrEqualTo(604800);
        assertThat(expiry - now).isGreaterThan(600000);
    }

    @Test
    void differentSecretsProduceDifferentTokens() {
        FileUploadProperties otherProps = new FileUploadProperties();
        otherProps.setBaseUrl("http://localhost:8080");
        otherProps.setLinkSecret("a-completely-different-secret");
        DownloadLinkService otherLinks = new DownloadLinkService(otherProps);
        String token = otherLinks.createToken("file-123", 3600);
        assertThatThrownBy(() -> links.verifyToken(token))
                .isInstanceOf(DownloadLinkException.class);
    }
}
