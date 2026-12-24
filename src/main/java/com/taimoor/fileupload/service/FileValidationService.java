package com.taimoor.fileupload.service;

import com.taimoor.fileupload.config.FileUploadProperties;
import com.taimoor.fileupload.exception.InvalidFileException;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

/**
 * Guards the front door. A file is accepted only when it passes every
 * check: not empty, within the size limit, extension on the whitelist,
 * declared content type on the whitelist, and — for images and PDFs — the
 * first bytes actually match the format it claims to be. Renaming
 * {@code malware.exe} to {@code photo.png} is caught by the magic-byte
 * check, not by the extension alone.
 */
@Service
public class FileValidationService {

    /** Magic signatures checked against the first bytes of a file. */
    private static final Map<String, byte[][]> MAGIC_BYTES = Map.of(
            "png", new byte[][]{hex("89504E470D0A1A0A")},
            "jpg", new byte[][]{hex("FFD8FF")},
            "jpeg", new byte[][]{hex("FFD8FF")},
            "gif", new byte[][]{hex("474946383761"), hex("474946383961")},
            "webp", new byte[][]{hex("52494646")}, // RIFF....WEBP, checked specially
            "pdf", new byte[][]{hex("25504446")});

    private static final Set<String> IMAGE_EXTENSIONS = Set.of("png", "jpg", "jpeg", "gif", "webp");

    private final FileUploadProperties properties;

    public FileValidationService(FileUploadProperties properties) {
        this.properties = properties;
    }

    /** Runs every validation; throws {@link InvalidFileException} on failure. */
    public void validate(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new InvalidFileException("No file was uploaded, or the file is empty.");
        }
        if (file.getSize() > properties.getMaxFileSize()) {
            throw new InvalidFileException(
                    "File is " + file.getSize() + " bytes, over the limit of "
                            + properties.getMaxFileSize() + " bytes.", true);
        }
        String extension = extensionOf(file.getOriginalFilename());
        if (extension.isEmpty()) {
            throw new InvalidFileException("The file has no extension; "
                    + "allowed extensions are: " + properties.getAllowedExtensions() + ".");
        }
        if (!properties.getAllowedExtensions().contains(extension)) {
            throw new InvalidFileException("Extension '." + extension + "' is not allowed. "
                    + "Allowed extensions are: " + properties.getAllowedExtensions() + ".");
        }
        String contentType = file.getContentType();
        if (contentType == null || !properties.getAllowedContentTypes().contains(contentType)) {
            throw new InvalidFileException("Content type '" + contentType + "' is not allowed. "
                    + "Allowed content types are: " + properties.getAllowedContentTypes() + ".");
        }
        // Extension and content type must agree with each other.
        if (!contentTypeMatchesExtension(contentType, extension)) {
            throw new InvalidFileException("Content type '" + contentType
                    + "' does not match the file extension '." + extension + "'.");
        }
        checkMagicBytes(file, extension);
    }

    /** True when the declared content type is plausible for the extension. */
    static boolean contentTypeMatchesExtension(String contentType, String extension) {
        return switch (extension) {
            case "png" -> contentType.equals("image/png");
            case "jpg", "jpeg" -> contentType.equals("image/jpeg");
            case "gif" -> contentType.equals("image/gif");
            case "webp" -> contentType.equals("image/webp");
            case "pdf" -> contentType.equals("application/pdf");
            case "txt", "md" -> contentType.equals("text/plain")
                    || contentType.equals("text/markdown");
            case "csv" -> contentType.equals("text/csv") || contentType.equals("text/plain");
            case "docx" -> contentType.equals(
                    "application/vnd.openxmlformats-officedocument.wordprocessingml.document");
            case "xlsx" -> contentType.equals(
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
            default -> false;
        };
    }

    private void checkMagicBytes(MultipartFile file, String extension) {
        byte[][] signatures = MAGIC_BYTES.get(extension);
        if (signatures == null) {
            return; // No magic-byte rule for this type (txt, csv, docx, ...).
        }
        try {
            byte[] head = file.getBytes();
            int checkLength = Math.min(head.length, 12);
            boolean matches = false;
            for (byte[] signature : signatures) {
                if (matchesAt(head, checkLength, signature)) {
                    matches = true;
                    break;
                }
            }
            // WebP: RIFF header plus "WEBP" at offset 8.
            if ("webp".equals(extension) && matches) {
                matches = head.length >= 12
                        && head[8] == 'W' && head[9] == 'E' && head[10] == 'B' && head[11] == 'P';
            }
            if (!matches) {
                throw new InvalidFileException("The file's contents do not match its '."
                        + extension + "' extension — it may have been renamed.");
            }
        } catch (InvalidFileException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new InvalidFileException("Could not read the uploaded file: " + ex.getMessage());
        }
    }

    private static boolean matchesAt(byte[] head, int checkLength, byte[] signature) {
        if (checkLength < signature.length) {
            return false;
        }
        for (int i = 0; i < signature.length; i++) {
            if (head[i] != signature[i]) {
                return false;
            }
        }
        return true;
    }

    /** Lowercase extension without the dot, or "" when there is none. */
    public static String extensionOf(String filename) {
        if (filename == null) {
            return "";
        }
        int dot = filename.lastIndexOf('.');
        if (dot < 0 || dot == filename.length() - 1) {
            return "";
        }
        return filename.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    /** True for extensions we try to compress and thumbnail. */
    public static boolean isImageExtension(String extension) {
        return IMAGE_EXTENSIONS.contains(extension);
    }

    /** Strips directories, control characters and ".." from a client filename. */
    public static String sanitizeFilename(String filename) {
        if (filename == null || filename.isBlank()) {
            return "file";
        }
        String base = filename.replace('\\', '/');
        int slash = base.lastIndexOf('/');
        if (slash >= 0) {
            base = base.substring(slash + 1);
        }
        base = base.replaceAll("[\\p{Cntrl}]", "").replace("..", "").trim();
        return base.isEmpty() ? "file" : base;
    }

    private static byte[] hex(String hex) {
        return HexFormat.of().parseHex(hex);
    }
}
