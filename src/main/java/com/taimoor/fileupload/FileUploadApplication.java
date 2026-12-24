package com.taimoor.fileupload;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import com.taimoor.fileupload.config.FileUploadProperties;

/**
 * File Upload Service — validated multipart uploads, image compression and
 * thumbnails, signed time-limited download links.
 */
@SpringBootApplication
@EnableConfigurationProperties(FileUploadProperties.class)
public class FileUploadApplication {

    public static void main(String[] args) {
        SpringApplication.run(FileUploadApplication.class, args);
    }
}
