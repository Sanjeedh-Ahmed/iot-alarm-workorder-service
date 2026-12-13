package com.marinatower.common.security;

import com.marinatower.TestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The API key check (ApiKeyFilter). Unlike the other API tests, this class does NOT import
 * TestApiKeyConfiguration, so requests carry no key unless a test adds one.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@Transactional
class ApiKeySecurityTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void missingKeyGives401InTheStandardErrorShape() throws Exception {
        mvc.perform(get("/assets"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.errorCode").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.message").value("Missing X-API-Key header"))
                .andExpect(jsonPath("$.path").value("/assets"))
                .andExpect(jsonPath("$.timestamp").exists());
    }

    @Test
    void wrongKeyGives401() throws Exception {
        mvc.perform(get("/assets").header("X-API-Key", "guess"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Invalid API key"));
    }

    @Test
    void correctKeyIsLetThrough() throws Exception {
        mvc.perform(get("/assets").header("X-API-Key", "test-api-key"))
                .andExpect(status().isOk());
    }

    @Test
    void deviceMessageWithoutKeyIsRejectedAndNothingIsStored() throws Exception {
        mvc.perform(post("/ingest/leak").contentType(MediaType.TEXT_PLAIN).content("LEAK-201|2026-12-08T10:15:00Z|1|3.6V"))
                .andExpect(status().isUnauthorized());

        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM reading", Integer.class)).isZero();
    }

    @Test
    void unknownUrlWithoutKeyAlsoGives401() throws Exception {
        // The key is checked before anything else, so callers without it learn nothing about our URLs.
        mvc.perform(get("/secret-admin-page")).andExpect(status().isUnauthorized());
    }
}
