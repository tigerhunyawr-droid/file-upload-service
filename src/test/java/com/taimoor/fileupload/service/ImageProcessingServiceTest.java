package com.taimoor.fileupload.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.taimoor.fileupload.TestImages;
import com.taimoor.fileupload.config.FileUploadProperties;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ImageProcessingServiceTest {

    private ImageProcessingService images;

    @BeforeEach
    void setUp() {
        FileUploadProperties properties = new FileUploadProperties();
        properties.setImageMaxDimension(1600);
        properties.setJpegQuality(0.8f);
        properties.setThumbnailSize(200);
        images = new ImageProcessingService(properties);
    }

    private BufferedImage decode(byte[] bytes) throws Exception {
        return ImageIO.read(new ByteArrayInputStream(bytes));
    }

    @Test
    void compressDownscalesOversizedJpeg() throws Exception {
        byte[] original = TestImages.imageBytes(2000, 1000, "jpg");
        ImageProcessingService.ProcessedImage result = images.compress(original, "jpg");
        assertThat(result).isNotNull();
        assertThat(result.format()).isEqualTo("jpg");
        assertThat(result.width()).isEqualTo(1600);
        assertThat(result.height()).isEqualTo(800);
        assertThat(decode(result.bytes())).isNotNull();
    }

    @Test
    void compressKeepsSmallImageDimensions() throws Exception {
        byte[] original = TestImages.imageBytes(400, 300, "jpg");
        ImageProcessingService.ProcessedImage result = images.compress(original, "jpg");
        assertThat(result).isNotNull();
        assertThat(result.width()).isEqualTo(400);
        assertThat(result.height()).isEqualTo(300);
    }

    @Test
    void compressShrinksNoisyPng() {
        // Oversized noisy PNG: downscaling to 1600 px must shrink it.
        byte[] original = TestImages.noisyPngBytes(2000, 1500);
        ImageProcessingService.ProcessedImage result = images.compress(original, "png");
        assertThat(result).isNotNull();
        assertThat(result.format()).isEqualTo("png");
        assertThat(result.width()).isEqualTo(1600);
        assertThat(result.height()).isEqualTo(1200);
        assertThat(result.bytes().length).isLessThan(original.length);
    }

    @Test
    void compressReturnsNullForUndecodableBytes() {
        assertThat(images.compress("this is not an image".getBytes(), "jpg")).isNull();
        assertThat(images.compress(new byte[0], "png")).isNull();
    }

    @Test
    void thumbnailHasMaxSideOf200() throws Exception {
        byte[] original = TestImages.imageBytes(1200, 800, "jpg");
        ImageProcessingService.ProcessedImage thumb = images.thumbnail(original);
        assertThat(thumb).isNotNull();
        assertThat(thumb.format()).isEqualTo("jpg");
        assertThat(Math.max(thumb.width(), thumb.height())).isEqualTo(200);
        assertThat(thumb.width()).isEqualTo(200);
        assertThat(thumb.height()).isEqualTo(133);
        assertThat(decode(thumb.bytes())).isNotNull();
    }

    @Test
    void thumbnailReturnsNullForUndecodableBytes() {
        assertThat(images.thumbnail("nope".getBytes())).isNull();
    }

    @Test
    void dimensionsReportsWidthAndHeight() {
        int[] dims = images.dimensions(TestImages.imageBytes(640, 480, "png"));
        assertThat(dims).containsExactly(640, 480);
        assertThat(images.dimensions("garbage".getBytes())).isNull();
    }

    @Test
    void scaleToFitNeverUpscales() {
        BufferedImage small = new BufferedImage(100, 50, BufferedImage.TYPE_INT_RGB);
        assertThat(ImageProcessingService.scaleToFit(small, 1600)).isSameAs(small);
        BufferedImage wide = new BufferedImage(3000, 1000, BufferedImage.TYPE_INT_RGB);
        BufferedImage scaled = ImageProcessingService.scaleToFit(wide, 1500);
        assertThat(scaled.getWidth()).isEqualTo(1500);
        assertThat(scaled.getHeight()).isEqualTo(500);
    }
}
