package com.taimoor.fileupload.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.taimoor.fileupload.dto.UploadResponse;
import com.taimoor.fileupload.service.DownloadLinkService;
import com.taimoor.fileupload.service.FileService;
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
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.FileSystemUtils;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@TestPropertySource(properties = "fileupload.storage-dir=target/test-uploads")
class DownloadControllerTest {

    private static final Path STORAGE = Path.of("target/test-uploads");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private FileService fileService;

    @Autowired
    private DownloadLinkService links;

    @BeforeEach
    @AfterEach
    void cleanStorage() throws IOException {
        FileSystemUtils.deleteRecursively(STORAGE);
        Files.createDirectories(STORAGE);
    }

    private UploadResponse uploadHello() {
        return fileService.upload(new MockMultipartFile("file", "hello.txt", "text/plain",
                "hello download".getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void validTokenDownloadsFileBytes() throws Exception {
        UploadResponse uploaded = uploadHello();
        String token = links.createToken(uploaded.id(), 3600);
        mockMvc.perform(get("/d/" + token))
                .andExpect(status().isOk())
                .andExpect(content().string("hello download"))
                .andExpect(header().string("Content-Disposition",
                        org.hamcrest.Matchers.containsString("hello.txt")));
        assertThatDownloadCountIs(uploaded.id(), 1);
    }

    @Test
    void secondDownloadIncrementsCountAgain() throws Exception {
        UploadResponse uploaded = uploadHello();
        String token = links.createToken(uploaded.id(), 3600);
        mockMvc.perform(get("/d/" + token)).andExpect(status().isOk());
        mockMvc.perform(get("/d/" + token)).andExpect(status().isOk());
        assertThatDownloadCountIs(uploaded.id(), 2);
    }

    @Test
    void expiredTokenReturns410() throws Exception {
        UploadResponse uploaded = uploadHello();
        String token = links.createToken(uploaded.id(), -5);
        mockMvc.perform(get("/d/" + token))
                .andExpect(status().isGone())
                .andExpect(jsonPath("$.title").value("Download link expired"));
    }

    @Test
    void tamperedTokenReturns403() throws Exception {
        UploadResponse uploaded = uploadHello();
        String token = links.createToken(uploaded.id(), 3600);
        String[] parts = token.split("\\.");
        String tampered = parts[0] + "." + parts[1] + ".AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA";
        mockMvc.perform(get("/d/" + tampered))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.title").value("Invalid download link"));
    }

    @Test
    void malformedTokenReturns403() throws Exception {
        mockMvc.perform(get("/d/not-a-token"))
                .andExpect(status().isForbidden());
    }

    @Test
    void tokenForDeletedFileReturns404() throws Exception {
        UploadResponse uploaded = uploadHello();
        String token = links.createToken(uploaded.id(), 3600);
        fileService.delete(uploaded.id());
        mockMvc.perform(get("/d/" + token))
                .andExpect(status().isNotFound());
    }

    private void assertThatDownloadCountIs(String fileId, long expected) {
        long actual = fileService.getMetadata(fileId).downloadCount();
        org.assertj.core.api.Assertions.assertThat(actual).isEqualTo(expected);
    }
}
