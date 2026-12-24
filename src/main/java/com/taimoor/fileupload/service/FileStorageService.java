package com.taimoor.fileupload.service;

import com.taimoor.fileupload.config.FileUploadProperties;
import jakarta.annotation.PostConstruct;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

/**
 * Disk storage. Files are written under generated UUID names inside the
 * configured storage directory — the uploader's filename is never used as
 * a path, so directory traversal is impossible by construction.
 */
@Service
public class FileStorageService {

    private final Path storageDir;

    public FileStorageService(FileUploadProperties properties) {
        this.storageDir = Path.of(properties.getStorageDir()).toAbsolutePath().normalize();
    }

    @PostConstruct
    void createStorageDir() {
        try {
            Files.createDirectories(storageDir);
        } catch (IOException ex) {
            throw new UncheckedIOException("Could not create storage directory " + storageDir, ex);
        }
    }

    /** Stores the upload and returns the generated filename on disk. */
    public String store(MultipartFile file, String extension) {
        String storedName = UUID.randomUUID() + "." + extension;
        Path target = resolve(storedName);
        try (InputStream in = file.getInputStream()) {
            Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException ex) {
            throw new UncheckedIOException("Could not store uploaded file", ex);
        }
        return storedName;
    }

    /** Writes raw bytes as a new stored file (used for compressed images). */
    public String storeBytes(byte[] bytes, String extension) {
        String storedName = UUID.randomUUID() + "." + extension;
        Path target = resolve(storedName);
        try {
            Files.write(target, bytes);
        } catch (IOException ex) {
            throw new UncheckedIOException("Could not store file bytes", ex);
        }
        return storedName;
    }

    /** Reads a stored file back as bytes. */
    public byte[] read(String storedFilename) {
        try {
            return Files.readAllBytes(resolve(storedFilename));
        } catch (IOException ex) {
            throw new UncheckedIOException("Could not read stored file " + storedFilename, ex);
        }
    }

    /** Opens a stored file for streaming (downloads). */
    public InputStream openStream(String storedFilename) {
        try {
            return Files.newInputStream(resolve(storedFilename));
        } catch (IOException ex) {
            throw new UncheckedIOException("Could not open stored file " + storedFilename, ex);
        }
    }

    /** Size of a stored file in bytes, or -1 when it is missing. */
    public long sizeOf(String storedFilename) {
        try {
            return Files.size(resolve(storedFilename));
        } catch (IOException ex) {
            return -1;
        }
    }

    /** Deletes a stored file; missing files are silently ignored. */
    public void delete(String storedFilename) {
        if (storedFilename == null) {
            return;
        }
        try {
            Files.deleteIfExists(resolve(storedFilename));
        } catch (IOException ex) {
            throw new UncheckedIOException("Could not delete stored file " + storedFilename, ex);
        }
    }

    /** SHA-256 hex digest of a stored file. */
    public String sha256(String storedFilename) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            try (InputStream in = new DigestInputStream(openStream(storedFilename), digest)) {
                in.transferTo(OutputStream.nullOutputStream());
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is not available on this JVM", ex);
        } catch (IOException ex) {
            throw new UncheckedIOException("Could not hash stored file " + storedFilename, ex);
        }
    }

    /** Resolves a generated filename inside the storage dir — nothing else. */
    private Path resolve(String storedFilename) {
        Path target = storageDir.resolve(storedFilename).normalize();
        if (!target.startsWith(storageDir)) {
            throw new SecurityException("Refusing to resolve a path outside the storage directory");
        }
        return target;
    }
}
