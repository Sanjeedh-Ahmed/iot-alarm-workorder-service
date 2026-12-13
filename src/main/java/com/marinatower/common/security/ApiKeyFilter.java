package com.marinatower.common.security;

import com.marinatower.common.ErrorCode;
import com.marinatower.common.ErrorResponseContext;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;

/**
 * Checks the X-API-Key header on EVERY request, before any controller runs
 * (like a Struts interceptor). Missing or wrong key -> 401 JSON, and the request stops here.
 *
 * The expected key comes from the API_KEY environment variable (.env locally), never from the code.
 */
@Component
public class ApiKeyFilter extends OncePerRequestFilter {

    private static final Logger LOGGER = LoggerFactory.getLogger(ApiKeyFilter.class);

    public static final String API_KEY_HEADER = "X-API-Key";

    private final byte[] expectedKey;
    private final ObjectMapper objectMapper;

    public ApiKeyFilter(@Value("${app.security.api-key}") String apiKey, ObjectMapper objectMapper) {
        // An empty key would let every request in: refuse to start instead.
        if (StringUtils.isBlank(apiKey)) {
            throw new IllegalStateException("API_KEY is empty: set it in .env or the environment");
        }
        this.expectedKey = apiKey.getBytes(StandardCharsets.UTF_8);
        this.objectMapper = objectMapper;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String givenKey = request.getHeader(API_KEY_HEADER);

        if (StringUtils.isBlank(givenKey)) {
            reject(request, response, "Missing " + API_KEY_HEADER + " header");
            return;
        }
        // MessageDigest.isEqual takes the same time however many characters match,
        // so the response time does not help someone guess the key.
        if (!MessageDigest.isEqual(expectedKey, givenKey.getBytes(StandardCharsets.UTF_8))) {
            reject(request, response, "Invalid API key");
            return;
        }

        filterChain.doFilter(request, response);   // key is correct: continue to the controller
    }

    /** Writes the same JSON error shape as RestExceptionHandler, with status 401. */
    private void reject(HttpServletRequest request, HttpServletResponse response, String message) throws IOException {
        LOGGER.warn("{} {} -> UNAUTHORIZED: {}", request.getMethod(), request.getRequestURI(), message);

        ErrorResponseContext error = new ErrorResponseContext();
        error.setTimestamp(Instant.now());
        error.setStatus(ErrorCode.UNAUTHORIZED.getHttpStatus().value());
        error.setErrorCode(ErrorCode.UNAUTHORIZED.name());
        error.setMessage(message);
        error.setPath(request.getRequestURI());

        response.setStatus(ErrorCode.UNAUTHORIZED.getHttpStatus().value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        objectMapper.writeValue(response.getWriter(), error);
    }
}
