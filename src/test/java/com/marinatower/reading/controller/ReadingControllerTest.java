package com.marinatower.reading.controller;

import com.marinatower.TestApiKeyConfiguration;
import com.marinatower.TestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** GET /assets/{id}/readings and /latest over HTTP (MockMvc), on a real MySQL. Each test is rolled back. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, TestApiKeyConfiguration.class})
@Transactional
class ReadingControllerTest {

    @Autowired
    private MockMvc mvc;

    private void sendTemperature(long epochSeconds, double temperature) throws Exception {
        mvc.perform(post("/ingest/temperature").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"devId\":\"TMP-101\",\"ts\":" + epochSeconds + ",\"t\":" + temperature + ",\"bat\":87}"))
                .andExpect(status().isCreated());
    }

    @Test
    void readingsInATimeRangeNewestFirst() throws Exception {
        sendTemperature(1796710000, 24.0);
        sendTemperature(1796710060, 24.5);
        sendTemperature(1796710120, 25.0);

        mvc.perform(get("/assets/1/readings").param("from", "1796710060000").param("to", "1796710120000"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(4))   // 2 messages x (temperature + battery)
                .andExpect(jsonPath("$[0].ttime").value(1796710120000L))
                .andExpect(jsonPath("$[0].deviceId").value("TMP-101"));
    }

    @Test
    void latestValueOfEachMetric() throws Exception {
        sendTemperature(1796710000, 24.0);
        sendTemperature(1796710060, 26.5);

        mvc.perform(get("/assets/1/latest"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[1].metric").value("temperature"))
                .andExpect(jsonPath("$[1].value").value(26.5));
    }

    @Test
    void fromAfterToGives400() throws Exception {
        mvc.perform(get("/assets/1/readings").param("from", "200").param("to", "100"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void unknownAssetGives404() throws Exception {
        mvc.perform(get("/assets/99/latest"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value(containsString("Asset 99 not found")));
    }

    @Test
    void deleteIsNotSupportedForReadings() throws Exception {
        mvc.perform(delete("/assets/1/readings")).andExpect(status().isMethodNotAllowed());
    }
}
