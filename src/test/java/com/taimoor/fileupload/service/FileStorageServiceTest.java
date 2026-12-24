package com.taimoor.fileupload.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.taimoor.fileupload.config.FileUploadProperties;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;

class FileStorageServiceTest {

    @TempDir
    Path tempDir;

    private FileStorageService storage;

    @BeforeEach
    void setUp() {
        FileUploadProperties properties = new FileUploadProperties();
        properties.setStorageDir(tempDir.toString());
        storage = new FileStorageService(properties);
        storage.createStorageDir();
    }

    private MockMultipartFile multipart(String name, byte[] bytes) {
        return new MockMultipartFile("file", name, "text/plain", bytes);
    }

    @Test
    void storeAndReadRoundTrip() {
        String stored = storage.store(multipart("hello.txt",
                "hello world".getBytes(StandardCharsets.UTF_8)), "txt");
        assertThat(stored).endsWith(".txt");
        assertThat(storage.read(stored)).isEqualTo("hello world".getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void storedNamesAreUnique() {
        String first = storage.store(multipart("a.txt", "one".getBytes(StandardCharsets.UTF_8)), "txt");
        String second = storage.store(multipart("a.txt", "two".getBytes(StandardCharsets.UTF_8)), "txt");
        assertThat(first).isNotEqualTo(second);
        assertThat(storage.read(first)).isEqualTo("one".getBytes(StandardCharsets.UTF_8));
        assertThat(storage.read(second)).isEqualTo("two".getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void storeBytesWritesRawContent() {
        String stored = storage.storeBytes(new byte[]{9, 8, 7}, "bin");
        assertThat(storage.read(stored)).isEqualTo(new byte[]{9, 8, 7});
    }

    @Test
    void sizeOfReportsStoredBytes() {
        String stored = storage.store(multipart("x.txt", "12345".getBytes(StandardCharsets.UTF_8)), "txt");
        assertThat(storage.sizeOf(stored)).isEqualTo(5);
        assertThat(storage.sizeOf("does-not-exist.txt")).isEqualTo(-1);
    }

    @Test
    void sha256MatchesKnownDigest() {
        String stored = storage.store(multipart("x.txt", "abc".getBytes(StandardCharsets.UTF_8)), "txt");
        // SHA-256 of "abc", a well-known test vector.
        assertThat(storage.sha256(stored))
                .isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
    }

    @Test
    void deleteRemovesFileAndIgnoresMissing() {
        String stored = storage.store(multipart("x.txt", "bye".getBytes(StandardCharsets.UTF_8)), "txt");
        storage.delete(stored);
        assertThat(storage.sizeOf(stored)).isEqualTo(-1);
        storage.delete(stored); // second delete must not throw
        storage.delete(null); // null must not throw
    }

    @Test
    void refusesPathsOutsideStorageDirectory() {
        assertThatThrownBy(() -> storage.read("../escape.txt"))
                .isInstanceOf(SecurityException.class);
        assertThatThrownBy(() -> storage.read("subdir/../../escape.txt"))
                .isInstanceOf(SecurityException.class);
    }
}
