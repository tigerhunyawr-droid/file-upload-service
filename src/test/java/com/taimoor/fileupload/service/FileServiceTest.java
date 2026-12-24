package com.taimoor.fileupload.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.taimoor.fileupload.TestImages;
import com.taimoor.fileupload.dto.UploadResponse;
import com.taimoor.fileupload.exception.InvalidFileException;
import com.taimoor.fileupload.exception.StoredFileNotFoundException;
import com.taimoor.fileupload.repository.StoredFileRepository;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.FileSystemUtils;

/**
 * End-to-end service tests against the real (H2) database and real disk
 * storage in target/test-uploads. The database rolls back after each test;
 * the storage directory is wiped before and after each test.
 */
@SpringBootTest
@Transactional
@TestPropertySource(properties = "fileupload.storage-dir=target/test-uploads")
class FileServiceTest {

    private static final Path STORAGE = Path.of("target/test-uploads");

    @Autowired
    private FileService fileService;

    @Autowired
    private StoredFileRepository files;

    @Autowired
    private DownloadLinkService links;

    @BeforeEach
    @AfterEach
    void cleanStorage() throws IOException {
        FileSystemUtils.deleteRecursively(STORAGE);
        Files.createDirectories(STORAGE);
    }

    private MockMultipartFile textFile(String name, String content) {
        return new MockMultipartFile("file", name, "text/plain",
                content.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void uploadTextFileStoresMetadata() {
        UploadResponse response = fileService.upload(textFile("notes.txt", "hello world"));
        assertThat(response.id()).isNotBlank();
        assertThat(response.originalFilename()).isEqualTo("notes.txt");
        assertThat(response.contentType()).isEqualTo("text/plain");
        assertThat(response.sizeBytes()).isEqualTo(11);
        assertThat(response.compressed()).isFalse();
        assertThat(response.sha256()).hasSize(64);
        assertThat(response.hasThumbnail()).isFalse();
        assertThat(response.downloadUrl()).contains("/d/");
        assertThat(files.findById(response.id())).isPresent();
    }

    @Test
    void uploadLargeJpegIsCompressedWithThumbnail() {
        byte[] jpeg = TestImages.imageBytes(2000, 1000, "jpg");
        MockMultipartFile file = new MockMultipartFile("file", "big.jpg", "image/jpeg", jpeg);
        UploadResponse response = fileService.upload(file);
        assertThat(response.compressed()).isTrue();
        assertThat(response.bytesSaved()).isGreaterThan(0);
        assertThat(response.width()).isEqualTo(1600);
        assertThat(response.height()).isEqualTo(800);
        assertThat(response.hasThumbnail()).isTrue();
    }

    @Test
    void uploadGifIsStoredAsIsButStillGetsThumbnail() {
        // A real GIF: build one from a PNG's pixels via ImageIO.
        byte[] gif = gifBytes(300, 200);
        MockMultipartFile file = new MockMultipartFile("file", "anim.gif", "image/gif", gif);
        UploadResponse response = fileService.upload(file);
        // Not recompressed (animation would be destroyed)...
        assertThat(response.compressed()).isFalse();
        assertThat(response.sizeBytes()).isEqualTo((long) gif.length);
        // ...but dimensions and a thumbnail are still recorded.
        assertThat(response.width()).isEqualTo(300);
        assertThat(response.height()).isEqualTo(200);
        assertThat(response.hasThumbnail()).isTrue();
    }

    @Test
    void uploadRejectedFileThrows() {
        MockMultipartFile exe = new MockMultipartFile("file", "evil.exe",
                "application/octet-stream", new byte[]{1, 2, 3});
        assertThatThrownBy(() -> fileService.upload(exe))
                .isInstanceOf(InvalidFileException.class);
        assertThat(files.count()).isZero();
    }

    @Test
    void listReturnsNewestFirstAndFiltersByType() {
        fileService.upload(textFile("a.txt", "a"));
        fileService.upload(textFile("b.txt", "b"));
        byte[] jpeg = TestImages.imageBytes(50, 50, "jpg");
        fileService.upload(new MockMultipartFile("file", "p.jpg", "image/jpeg", jpeg));

        var all = fileService.list(null, org.springframework.data.domain.PageRequest.of(0, 10));
        assertThat(all.getTotalElements()).isEqualTo(3);
        var images = fileService.list("image/",
                org.springframework.data.domain.PageRequest.of(0, 10));
        assertThat(images.getTotalElements()).isEqualTo(1);
        assertThat(images.getContent().get(0).contentType()).isEqualTo("image/jpeg");
    }

    @Test
    void getMetadataForUnknownIdThrows() {
        assertThatThrownBy(() -> fileService.getMetadata("no-such-id"))
                .isInstanceOf(StoredFileNotFoundException.class);
    }

    @Test
    void downloadLinkRoundTrip() {
        UploadResponse uploaded = fileService.upload(textFile("a.txt", "content"));
        var link = fileService.createDownloadLink(uploaded.id(), 3600L);
        assertThat(link.fileId()).isEqualTo(uploaded.id());
        assertThat(link.downloadUrl()).contains("/d/");
        String token = link.downloadUrl().substring(link.downloadUrl().indexOf("/d/") + 3);
        assertThat(links.verifyToken(token)).isEqualTo(uploaded.id());
    }

    @Test
    void openForDownloadCountsDownloads() throws Exception {
        UploadResponse uploaded = fileService.upload(textFile("a.txt", "content"));
        var download = fileService.openForDownload(uploaded.id());
        try (var stream = download.stream()) {
            assertThat(new String(stream.readAllBytes(), StandardCharsets.UTF_8))
                    .isEqualTo("content");
        }
        assertThat(files.findById(uploaded.id()).orElseThrow().getDownloadCount()).isEqualTo(1);
    }

    @Test
    void thumbnailIsNullForTextFiles() {
        UploadResponse uploaded = fileService.upload(textFile("a.txt", "content"));
        assertThat(fileService.openThumbnail(uploaded.id())).isNull();
    }

    @Test
    void deleteRemovesRowAndDiskFiles() throws Exception {
        byte[] jpeg = TestImages.imageBytes(400, 300, "jpg");
        UploadResponse uploaded = fileService.upload(
                new MockMultipartFile("file", "p.jpg", "image/jpeg", jpeg));
        assertThat(Files.list(STORAGE).count()).isEqualTo(2); // image + thumbnail
        fileService.delete(uploaded.id());
        assertThat(files.findById(uploaded.id())).isEmpty();
        assertThat(Files.list(STORAGE).count()).isZero();
        assertThatThrownBy(() -> fileService.delete(uploaded.id()))
                .isInstanceOf(StoredFileNotFoundException.class);
    }

    private static byte[] gifBytes(int width, int height) {
        java.awt.image.BufferedImage image =
                new java.awt.image.BufferedImage(width, height, java.awt.image.BufferedImage.TYPE_INT_RGB);
        java.awt.Graphics2D g = image.createGraphics();
        g.setColor(java.awt.Color.RED);
        g.fillRect(0, 0, width, height);
        g.dispose();
        try (java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream()) {
            javax.imageio.ImageIO.write(image, "gif", out);
            return out.toByteArray();
        } catch (IOException ex) {
            throw new IllegalStateException(ex);
        }
    }
}
