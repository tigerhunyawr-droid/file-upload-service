package com.taimoor.fileupload.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.taimoor.fileupload.TestImages;
import com.taimoor.fileupload.config.FileUploadProperties;
import com.taimoor.fileupload.exception.InvalidFileException;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

class FileValidationServiceTest {

    private FileUploadProperties properties;
    private FileValidationService validation;

    @BeforeEach
    void setUp() {
        properties = new FileUploadProperties();
        validation = new FileValidationService(properties);
    }

    private MockMultipartFile file(String name, String contentType, byte[] bytes) {
        return new MockMultipartFile("file", name, contentType, bytes);
    }

    @Test
    void acceptsPlainTextFile() {
        validation.validate(file("notes.txt", "text/plain", "hello world".getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void acceptsRealPng() {
        validation.validate(file("photo.png", "image/png", TestImages.imageBytes(100, 80, "png")));
    }

    @Test
    void acceptsRealJpeg() {
        validation.validate(file("photo.jpg", "image/jpeg", TestImages.imageBytes(100, 80, "jpg")));
    }

    @Test
    void acceptsPdfWithCorrectMagicBytes() {
        validation.validate(file("doc.pdf", "application/pdf",
                "%PDF-1.4 fake but correctly headed".getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void rejectsEmptyFile() {
        assertThatThrownBy(() -> validation.validate(file("empty.txt", "text/plain", new byte[0])))
                .isInstanceOf(InvalidFileException.class)
                .hasMessageContaining("empty");
    }

    @Test
    void rejectsOversizedFile() {
        properties.setMaxFileSize(10);
        assertThatThrownBy(() -> validation.validate(
                file("big.txt", "text/plain", "this is longer than ten bytes".getBytes(StandardCharsets.UTF_8))))
                .isInstanceOf(InvalidFileException.class)
                .satisfies(ex -> assertThat(((InvalidFileException) ex).isTooLarge()).isTrue());
    }

    @Test
    void rejectsDisallowedExtension() {
        assertThatThrownBy(() -> validation.validate(
                file("malware.exe", "application/octet-stream", new byte[]{1, 2, 3})))
                .isInstanceOf(InvalidFileException.class)
                .hasMessageContaining(".exe");
    }

    @Test
    void rejectsFileWithoutExtension() {
        assertThatThrownBy(() -> validation.validate(
                file("README", "text/plain", "hello".getBytes(StandardCharsets.UTF_8))))
                .isInstanceOf(InvalidFileException.class)
                .hasMessageContaining("no extension");
    }

    @Test
    void rejectsDisallowedContentType() {
        assertThatThrownBy(() -> validation.validate(
                file("notes.txt", "application/octet-stream", "hello".getBytes(StandardCharsets.UTF_8))))
                .isInstanceOf(InvalidFileException.class)
                .hasMessageContaining("Content type");
    }

    @Test
    void rejectsContentTypeExtensionMismatch() {
        assertThatThrownBy(() -> validation.validate(
                file("photo.png", "image/jpeg", TestImages.imageBytes(10, 10, "jpg"))))
                .isInstanceOf(InvalidFileException.class)
                .hasMessageContaining("does not match");
    }

    @Test
    void rejectsRenamedExeDisguisedAsPng() {
        // Correct content type, wrong bytes: the magic-byte check must catch it.
        assertThatThrownBy(() -> validation.validate(
                file("cute.png", "image/png", "MZ fake executable".getBytes(StandardCharsets.UTF_8))))
                .isInstanceOf(InvalidFileException.class)
                .hasMessageContaining("do not match");
    }

    @Test
    void rejectsTextDisguisedAsPdf() {
        assertThatThrownBy(() -> validation.validate(
                file("doc.pdf", "application/pdf", "not a pdf at all".getBytes(StandardCharsets.UTF_8))))
                .isInstanceOf(InvalidFileException.class)
                .hasMessageContaining("do not match");
    }

    @Test
    void extensionOfHandlesEdgeCases() {
        assertThat(FileValidationService.extensionOf("photo.PNG")).isEqualTo("png");
        assertThat(FileValidationService.extensionOf("archive.tar.gz")).isEqualTo("gz");
        assertThat(FileValidationService.extensionOf("no-extension")).isEqualTo("");
        assertThat(FileValidationService.extensionOf("trailing.")).isEqualTo("");
        assertThat(FileValidationService.extensionOf(null)).isEqualTo("");
    }

    @Test
    void sanitizeFilenameStripsPathsAndTraversal() {
        assertThat(FileValidationService.sanitizeFilename("../../etc/passwd"))
                .isEqualTo("passwd");
        assertThat(FileValidationService.sanitizeFilename("C:\\Users\\x\\photo.png"))
                .isEqualTo("photo.png");
        assertThat(FileValidationService.sanitizeFilename("..")).isEqualTo("file");
        assertThat(FileValidationService.sanitizeFilename(null)).isEqualTo("file");
        assertThat(FileValidationService.sanitizeFilename("normal file.txt"))
                .isEqualTo("normal file.txt");
    }

    @Test
    void isImageExtensionRecognisesImagesOnly() {
        assertThat(FileValidationService.isImageExtension("png")).isTrue();
        assertThat(FileValidationService.isImageExtension("jpg")).isTrue();
        assertThat(FileValidationService.isImageExtension("pdf")).isFalse();
        assertThat(FileValidationService.isImageExtension("exe")).isFalse();
    }
}
