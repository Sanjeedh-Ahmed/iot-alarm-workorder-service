package com.marinatower.ingest.controller;

import com.marinatower.TestApiKeyConfiguration;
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
 * Calls POST /ingest/{deviceType} like Postman would (MockMvc = a fake HTTP client,
 * no real port needed), on a real MySQL. Each test is rolled back.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, TestApiKeyConfiguration.class})
@Transactional
class IngestControllerTest {

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;

    private int readingCount() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM reading", Integer.class);
    }

    @Test
    void fcuMessageIsStored() throws Exception {
        mvc.perform(post("/ingest/fcu").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"serial\":\"FCU-301\",\"time\":\"2026-12-08 10:15:00\",\"data\":\"01001A\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.deviceType").value("fcu"))
                .andExpect(jsonPath("$.deviceIds[0]").value("FCU-301"))
                .andExpect(jsonPath("$.stored").value(3));
        assertThat(readingCount()).isEqualTo(3);
    }

    @Test
    void temperatureMessageIsStored() throws Exception {
        mvc.perform(post("/ingest/temperature").contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"devId\": \"TMP-101\", \"ts\": 1765000000, \"t\": 29.4, \"bat\": 87 }"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.stored").value(2));
    }

    @Test
    void leakMessageAsPlainTextIsStored() throws Exception {
        mvc.perform(post("/ingest/leak").contentType(MediaType.TEXT_PLAIN)
                        .content("LEAK-201|2026-12-08T10:15:00Z|1|3.6V"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.stored").value(2));
    }

    @Test
    void badMessageGives400InTheStandardErrorShape() throws Exception {
        mvc.perform(post("/ingest/leak").contentType(MediaType.TEXT_PLAIN)
                        .content("LEAK-201|2026-12-08T10:15:00Z|2|3.6V"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("Invalid leak state")))
                .andExpect(jsonPath("$.path").value("/ingest/leak"))
                .andExpect(jsonPath("$.timestamp").exists());
        assertThat(readingCount()).isZero();
    }

    @Test
    void unknownDeviceTypeGives400() throws Exception {
        mvc.perform(post("/ingest/humidity").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("Unknown device type 'humidity'")));
    }

    @Test
    void unknownDeviceGives400() throws Exception {
        mvc.perform(post("/ingest/fcu").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"serial\":\"FCU-999\",\"time\":\"2026-12-08 10:15:00\",\"data\":\"01001A\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Unknown device 'FCU-999': it is not in the asset register"));
        assertThat(readingCount()).isZero();
    }

    @Test
    void emptyBodyGives400() throws Exception {
        mvc.perform(post("/ingest/fcu").contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void wrongMethodGives405AndUnknownUrlGives404() throws Exception {
        mvc.perform(get("/ingest/fcu"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.status").value(405));
        mvc.perform(get("/no-such-page"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }
}
