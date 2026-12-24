package com.taimoor.fileupload.config;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.info.Info;
import org.springframework.context.annotation.Configuration;

/** Swagger UI metadata — the API docs live at /swagger-ui.html. */
@Configuration
@OpenAPIDefinition(info = @Info(
        title = "File Upload Service",
        version = "1.0.0",
        description = "Validated multipart uploads, image compression and thumbnails, "
                + "signed time-limited download links, and file metadata."))

public class OpenApiConfig {
}
