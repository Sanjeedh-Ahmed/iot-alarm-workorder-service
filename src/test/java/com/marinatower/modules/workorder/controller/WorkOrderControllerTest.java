package com.marinatower.modules.workorder.controller;

import com.marinatower.TestApiKeyConfiguration;
import com.marinatower.TestcontainersConfiguration;
import com.jayway.jsonpath.JsonPath;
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

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The work order API over HTTP (MockMvc), from a device message to a closed work order. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, TestApiKeyConfiguration.class})
@Transactional
class WorkOrderControllerTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private long sendLeakAndGetWorkOrderId() throws Exception {
        mvc.perform(post("/ingest/leak").contentType(MediaType.TEXT_PLAIN).content("LEAK-201|2026-12-08T10:15:00Z|1|3.6V"))
                .andExpect(status().isCreated());
        return jdbcTemplate.queryForObject("SELECT id FROM work_order", Long.class);
    }

    @Test
    void fromLeakMessageToClosedWorkOrder() throws Exception {
        long id = sendLeakAndGetWorkOrderId();

        mvc.perform(get("/work-orders").param("status", "OPEN").param("priority", "CRITICAL"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].location").value("Marina Tower / Floor 1 / Pantry"));

        mvc.perform(post("/work-orders/" + id + "/assign").header("X-User-Id", 2)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"technicianId\": 4}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ASSIGNED"))
                .andExpect(jsonPath("$.assignedToName").value("Ravi"));

        mvc.perform(post("/work-orders/" + id + "/start").header("X-User-Id", 4))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("IN_PROGRESS"));

        mvc.perform(post("/work-orders/" + id + "/close").header("X-User-Id", 4)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"notes\": \"Fixed the pipe joint\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CLOSED"))
                .andExpect(jsonPath("$.closingNotes").value("Fixed the pipe joint"));

        mvc.perform(get("/work-orders/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.history.length()").value(4))
                .andExpect(jsonPath("$.history[1].performedByName").value("Facility Admin"))
                .andExpect(jsonPath("$.history[3].performedByName").value("Ravi"));
    }

    @Test
    void invalidMoveGives409() throws Exception {
        long id = sendLeakAndGetWorkOrderId();

        mvc.perform(post("/work-orders/" + id + "/close").header("X-User-Id", 4)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"notes\": \"done\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("CONFLICT"))
                .andExpect(jsonPath("$.message").value(containsString("it is OPEN")));
    }

    @Test
    void missingUserHeaderGives400() throws Exception {
        long id = sendLeakAndGetWorkOrderId();

        mvc.perform(post("/work-orders/" + id + "/start"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("X-User-Id is required")));
    }

    @Test
    void unknownWorkOrderGives404() throws Exception {
        mvc.perform(get("/work-orders/999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Work order 999 not found"));
    }

    @Test
    void createByHandThenUpdateIsRecordedInHistory() throws Exception {
        String body = mvc.perform(post("/work-orders").header("X-User-Id", 2).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Ceiling stain\",\"description\":\"Brown stain near the vent\","
                                + "\"assetId\":4,\"priority\":\"low\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andExpect(jsonPath("$.priority").value("LOW"))
                .andExpect(jsonPath("$.alarmId").value(-1))
                .andExpect(jsonPath("$.createdByName").value("Facility Admin"))
                .andReturn().getResponse().getContentAsString();
        long id = readId(body);

        mvc.perform(put("/work-orders/" + id).header("X-User-Id", 2).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Ceiling stain\",\"description\":\"Brown stain near the vent\","
                                + "\"priority\":\"HIGH\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.priority").value("HIGH"))
                .andExpect(jsonPath("$.history[1].action").value("UPDATED"))
                .andExpect(jsonPath("$.history[1].details").value("priority: LOW -> HIGH"))
                .andExpect(jsonPath("$.history[1].performedByName").value("Facility Admin"));
    }

    @Test
    void createByHandNeedsAnExistingAsset() throws Exception {
        mvc.perform(post("/work-orders").header("X-User-Id", 2).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"x\",\"description\":\"y\",\"assetId\":99,\"priority\":\"LOW\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Asset 99 does not exist"));
    }

    @Test
    void deleteIsNotSupportedForWorkOrders() throws Exception {
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete("/work-orders/1"))
                .andExpect(status().isMethodNotAllowed());
    }

    /** The top-level "id" of a JSON response. */
    private long readId(String body) {
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }
}
