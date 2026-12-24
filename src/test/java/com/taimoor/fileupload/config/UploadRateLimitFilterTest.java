package com.taimoor.fileupload.config;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.servlet.FilterChain;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class UploadRateLimitFilterTest {

    private UploadRateLimitFilter filterWithLimit(int perMinute) {
        FileUploadProperties properties = new FileUploadProperties();
        properties.setRateLimitPerMinute(perMinute);
        properties.setRateLimitEnabled(true);
        return new UploadRateLimitFilter(properties);
    }

    private MockHttpServletRequest uploadRequest(String ip) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setMethod("POST");
        request.setRequestURI("/api/v1/files");
        request.setRemoteAddr(ip);
        return request;
    }

    @Test
    void allowsRequestsWithinLimit() throws Exception {
        UploadRateLimitFilter filter = filterWithLimit(2);
        AtomicInteger chainCalls = new AtomicInteger();
        FilterChain chain = (req, res) -> chainCalls.incrementAndGet();
        filter.doFilter(uploadRequest("1.2.3.4"), new MockHttpServletResponse(), chain);
        filter.doFilter(uploadRequest("1.2.3.4"), new MockHttpServletResponse(), chain);
        assertThat(chainCalls.get()).isEqualTo(2);
    }

    @Test
    void blocksThirdRequestWith429ProblemJson() throws Exception {
        UploadRateLimitFilter filter = filterWithLimit(2);
        AtomicInteger chainCalls = new AtomicInteger();
        FilterChain chain = (req, res) -> chainCalls.incrementAndGet();
        HttpServletRequest request = uploadRequest("5.6.7.8");
        filter.doFilter(request, new MockHttpServletResponse(), chain);
        filter.doFilter(request, new MockHttpServletResponse(), chain);

        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, chain);
        assertThat(chainCalls.get()).isEqualTo(2);
        assertThat(response.getStatus()).isEqualTo(429);
        assertThat(response.getContentAsString()).contains("\"title\":\"Too many uploads\"");
        assertThat(response.getContentAsString()).contains("\"status\":429");
    }

    @Test
    void limitsArePerIp() throws Exception {
        UploadRateLimitFilter filter = filterWithLimit(1);
        AtomicInteger chainCalls = new AtomicInteger();
        FilterChain chain = (req, res) -> chainCalls.incrementAndGet();
        filter.doFilter(uploadRequest("1.1.1.1"), new MockHttpServletResponse(), chain);
        filter.doFilter(uploadRequest("2.2.2.2"), new MockHttpServletResponse(), chain);
        assertThat(chainCalls.get()).isEqualTo(2);
    }

    @Test
    void nonUploadRequestsAreNotLimited() throws Exception {
        UploadRateLimitFilter filter = filterWithLimit(1);
        AtomicInteger chainCalls = new AtomicInteger();
        FilterChain chain = (req, res) -> chainCalls.incrementAndGet();
        MockHttpServletRequest get = new MockHttpServletRequest();
        get.setMethod("GET");
        get.setRequestURI("/api/v1/files");
        get.setRemoteAddr("9.9.9.9");
        filter.doFilter(get, new MockHttpServletResponse(), chain);
        filter.doFilter(get, new MockHttpServletResponse(), chain);
        assertThat(chainCalls.get()).isEqualTo(2);
    }

    @Test
    void disabledLimiterLetsEverythingThrough() throws Exception {
        FileUploadProperties properties = new FileUploadProperties();
        properties.setRateLimitEnabled(false);
        UploadRateLimitFilter filter = new UploadRateLimitFilter(properties);
        AtomicInteger chainCalls = new AtomicInteger();
        FilterChain chain = (req, res) -> chainCalls.incrementAndGet();
        for (int i = 0; i < 5; i++) {
            filter.doFilter(uploadRequest("3.3.3.3"), new MockHttpServletResponse(), chain);
        }
        assertThat(chainCalls.get()).isEqualTo(5);
    }
}
