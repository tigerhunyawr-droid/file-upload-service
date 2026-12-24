package com.taimoor.fileupload.controller;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.taimoor.fileupload.TestImages;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.FileSystemUtils;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@TestPropertySource(properties = "fileupload.storage-dir=target/test-uploads")
class FileControllerTest {

    private static final Path STORAGE = Path.of("target/test-uploads");

    @Autowired
    private MockMvc mockMvc;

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

    private String uploadTextAndReturnId() throws Exception {
        MvcResult result = mockMvc.perform(multipart("/api/v1/files").file(textFile("a.txt", "hello")))
                .andExpect(status().isCreated())
                .andReturn();
        String body = result.getResponse().getContentAsString();
        // Minimal JSON parsing: "id":"<uuid>"
        int start = body.indexOf("\"id\":\"") + 6;
        int end = body.indexOf('"', start);
        return body.substring(start, end);
    }

    @Test
    void uploadTextFileReturns201WithMetadata() throws Exception {
        mockMvc.perform(multipart("/api/v1/files").file(textFile("notes.txt", "hello world")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.originalFilename", is("notes.txt")))
                .andExpect(jsonPath("$.contentType", is("text/plain")))
                .andExpect(jsonPath("$.sizeBytes", is(11)))
                .andExpect(jsonPath("$.compressed", is(false)))
                .andExpect(jsonPath("$.downloadUrl", containsString("/d/")))
                .andExpect(jsonPath("$.id").exists());
    }

    @Test
    void uploadImageReturnsCompressedFlagAndThumbnail() throws Exception {
        byte[] jpeg = TestImages.imageBytes(2000, 1000, "jpg");
        mockMvc.perform(multipart("/api/v1/files")
                        .file(new MockMultipartFile("file", "big.jpg", "image/jpeg", jpeg)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.compressed", is(true)))
                .andExpect(jsonPath("$.width", is(1600)))
                .andExpect(jsonPath("$.hasThumbnail", is(true)));
    }

    @Test
    void uploadDisallowedExtensionReturns400Problem() throws Exception {
        mockMvc.perform(multipart("/api/v1/files").file(
                        new MockMultipartFile("file", "evil.exe", "application/octet-stream",
                                new byte[]{1, 2, 3})))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title", is("Invalid file")))
                .andExpect(jsonPath("$.status", is(400)));
    }

    @Test
    void uploadEmptyFileReturns400() throws Exception {
        mockMvc.perform(multipart("/api/v1/files").file(
                        new MockMultipartFile("file", "empty.txt", "text/plain", new byte[0])))
                .andExpect(status().isBadRequest());
    }

    @Test
    void uploadDisguisedFileReturns400() throws Exception {
        mockMvc.perform(multipart("/api/v1/files").file(
                        new MockMultipartFile("file", "cute.png", "image/png",
                                "MZ not a png".getBytes(StandardCharsets.UTF_8))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail", containsString("do not match")));
    }

    @Test
    void listShowsUploadedFiles() throws Exception {
        uploadTextAndReturnId();
        mockMvc.perform(get("/api/v1/files"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].originalFilename", is("a.txt")));
    }

    @Test
    void listFiltersByContentType() throws Exception {
        uploadTextAndReturnId();
        mockMvc.perform(get("/api/v1/files").param("contentType", "image/"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(0)));
    }

    @Test
    void getUnknownIdReturns404Problem() throws Exception {
        mockMvc.perform(get("/api/v1/files/no-such-id"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.title", is("File not found")));
    }

    @Test
    void downloadLinkEndpointMintsLink() throws Exception {
        String id = uploadTextAndReturnId();
        mockMvc.perform(post("/api/v1/files/" + id + "/download-link")
                        .param("ttlSeconds", "600"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fileId", is(id)))
                .andExpect(jsonPath("$.downloadUrl", containsString("/d/")))
                .andExpect(jsonPath("$.expiresAt").exists());
    }

    @Test
    void downloadLinkForUnknownIdReturns404() throws Exception {
        mockMvc.perform(post("/api/v1/files/no-such-id/download-link"))
                .andExpect(status().isNotFound());
    }

    @Test
    void thumbnailForImageReturnsJpeg() throws Exception {
        byte[] jpeg = TestImages.imageBytes(400, 300, "jpg");
        MvcResult result = mockMvc.perform(multipart("/api/v1/files")
                        .file(new MockMultipartFile("file", "p.jpg", "image/jpeg", jpeg)))
                .andExpect(status().isCreated())
                .andReturn();
        String body = result.getResponse().getContentAsString();
        String id = body.substring(body.indexOf("\"id\":\"") + 6, body.indexOf('"', body.indexOf("\"id\":\"") + 6));
        mockMvc.perform(get("/api/v1/files/" + id + "/thumbnail"))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.IMAGE_JPEG));
    }

    @Test
    void thumbnailForTextFileReturns404() throws Exception {
        String id = uploadTextAndReturnId();
        mockMvc.perform(get("/api/v1/files/" + id + "/thumbnail"))
                .andExpect(status().isNotFound());
    }

    @Test
    void deleteRemovesFile() throws Exception {
        String id = uploadTextAndReturnId();
        mockMvc.perform(delete("/api/v1/files/" + id))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/v1/files/" + id))
                .andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/v1/files/" + id))
                .andExpect(status().isNotFound());
    }

    @Test
    void invalidPageSizeReturns400() throws Exception {
        mockMvc.perform(get("/api/v1/files").param("size", "0"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void unknownPathReturns404Problem() throws Exception {
        mockMvc.perform(get("/api/v1/nope"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.title", is("Resource not found")));
    }
}
