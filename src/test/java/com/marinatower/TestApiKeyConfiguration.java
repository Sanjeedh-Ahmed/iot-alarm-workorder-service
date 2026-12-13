package com.marinatower;

import com.marinatower.common.security.ApiKeyFilter;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.MockMvcBuilderCustomizer;
import org.springframework.context.annotation.Bean;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

/**
 * Makes every MockMvc request in a test send the test API key (from application-test.properties),
 * so each API test does not repeat .header("X-API-Key", ...). ApiKeySecurityTest checks the 401 cases.
 */
@TestConfiguration(proxyBeanMethods = false)
public class TestApiKeyConfiguration {

    public static final String TEST_API_KEY = "test-api-key";

    @Bean
    MockMvcBuilderCustomizer sendTestApiKey() {
        return builder -> builder.defaultRequest(get("/").header(ApiKeyFilter.API_KEY_HEADER, TEST_API_KEY));
    }
}
