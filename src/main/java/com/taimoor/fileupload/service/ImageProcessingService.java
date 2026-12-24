package com.taimoor.fileupload.service;

import com.taimoor.fileupload.config.FileUploadProperties;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Iterator;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;
import org.springframework.stereotype.Service;

/**
 * Image compression and thumbnails with pure JDK {@link ImageIO} — no
 * native libraries, no extra dependencies. JPEGs are re-encoded at the
 * configured quality, PNGs are resized when oversized, and every image
 * gets a small thumbnail. GIFs and formats the JDK cannot decode (e.g.
 * WebP) are left untouched instead of failing the upload.
 */
@Service
public class ImageProcessingService {

    private final FileUploadProperties properties;

    public ImageProcessingService(FileUploadProperties properties) {
        this.properties = properties;
    }

    /** Result of processing one image: the bytes to store, plus dimensions. */
    public record ProcessedImage(byte[] bytes, String format, int width, int height) {
    }

    /**
     * Compresses an image: downscales it when its longest side exceeds the
     * configured maximum, then re-encodes it. Returns {@code null} when the
     * bytes are not a decodable image (caller then stores the original).
     */
    public ProcessedImage compress(byte[] originalBytes, String extension) {
        BufferedImage image = decode(originalBytes);
        if (image == null) {
            return null;
        }
        BufferedImage scaled = scaleToFit(image, properties.getImageMaxDimension());
        String format = "png".equals(extension) ? "png" : "jpg";
        try {
            byte[] bytes = encode(scaled, format, properties.getJpegQuality());
            return new ProcessedImage(bytes, format, scaled.getWidth(), scaled.getHeight());
        } catch (IOException ex) {
            return null;
        }
    }

    /** Builds a thumbnail (longest side = configured thumbnail size). */
    public ProcessedImage thumbnail(byte[] originalBytes) {
        BufferedImage image = decode(originalBytes);
        if (image == null) {
            return null;
        }
        BufferedImage scaled = scaleToFit(image, properties.getThumbnailSize());
        try {
            byte[] bytes = encode(scaled, "jpg", properties.getJpegQuality());
            return new ProcessedImage(bytes, "jpg", scaled.getWidth(), scaled.getHeight());
        } catch (IOException ex) {
            return null;
        }
    }

    /** Width and height of a decodable image, or {@code null} when undecodable. */
    public int[] dimensions(byte[] originalBytes) {
        BufferedImage image = decode(originalBytes);
        if (image == null) {
            return null;
        }
        return new int[]{image.getWidth(), image.getHeight()};
    }

    private BufferedImage decode(byte[] bytes) {
        try {
            return ImageIO.read(new ByteArrayInputStream(bytes));
        } catch (IOException ex) {
            return null;
        }
    }

    /**
     * Scales an image down so its longest side is at most {@code maxSide};
     * images already within the limit are returned unchanged.
     */
    static BufferedImage scaleToFit(BufferedImage image, int maxSide) {
        int width = image.getWidth();
        int height = image.getHeight();
        int longest = Math.max(width, height);
        if (longest <= maxSide) {
            return image;
        }
        double scale = (double) maxSide / longest;
        int newWidth = Math.max(1, (int) Math.round(width * scale));
        int newHeight = Math.max(1, (int) Math.round(height * scale));
        BufferedImage scaled = new BufferedImage(newWidth, newHeight,
                BufferedImage.TYPE_INT_RGB);
        Graphics2D g = scaled.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setRenderingHint(RenderingHints.KEY_RENDERING,
                RenderingHints.VALUE_RENDER_QUALITY);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                RenderingHints.VALUE_ANTIALIAS_ON);
        g.drawImage(image, 0, 0, newWidth, newHeight, null);
        g.dispose();
        return scaled;
    }

    private byte[] encode(BufferedImage image, String format, float quality) throws IOException {
        // JPEG has no alpha channel: flatten onto white first.
        BufferedImage rgb = image;
        if ("jpg".equals(format) && image.getColorModel().hasAlpha()) {
            rgb = new BufferedImage(image.getWidth(), image.getHeight(),
                    BufferedImage.TYPE_INT_RGB);
            Graphics2D g = rgb.createGraphics();
            g.setColor(java.awt.Color.WHITE);
            g.fillRect(0, 0, rgb.getWidth(), rgb.getHeight());
            g.drawImage(image, 0, 0, null);
            g.dispose();
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Iterator<ImageWriter> writers = ImageIO.getImageWritersByFormatName(format);
        if (!writers.hasNext()) {
            throw new IOException("No ImageIO writer for format '" + format + "'");
        }
        ImageWriter writer = writers.next();
        try (ImageOutputStream ios = ImageIO.createImageOutputStream(out)) {
            writer.setOutput(ios);
            ImageWriteParam params = writer.getDefaultWriteParam();
            if ("jpg".equals(format) && params.canWriteCompressed()) {
                params.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
                params.setCompressionQuality(quality);
            }
            writer.write(null, new IIOImage(rgb, null, null), params);
        } finally {
            writer.dispose();
        }
        return out.toByteArray();
    }
}
