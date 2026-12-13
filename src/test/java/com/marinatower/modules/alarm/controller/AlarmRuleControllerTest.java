package com.marinatower.modules.alarm.controller;

import com.marinatower.TestApiKeyConfiguration;
import com.marinatower.TestcontainersConfiguration;
import com.jayway.jsonpath.JsonPath;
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

/** /rules and /alarms over HTTP (MockMvc), on a real MySQL. Each test is rolled back. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, TestApiKeyConfiguration.class})
@Transactional
class AlarmRuleControllerTest {

    private static final String HIGH_SETPOINT_RULE =
            "{\"name\":\"High setpoint\",\"metric\":\"setpoint\",\"operator\":\">\",\"threshold\":30,"
                    + "\"durationMinutes\":0,\"severity\":\"LOW\"}";

    @Autowired
    private MockMvc mvc;

    @Test
    void theFiveStartingRulesAreListed() throws Exception {
        mvc.perform(get("/rules"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(5))
                .andExpect(jsonPath("$[0].name").value("High temperature"))
                .andExpect(jsonPath("$[0].operator").value(">"))
                .andExpect(jsonPath("$[0].threshold").value(28.0))
                .andExpect(jsonPath("$[0].durationMinutes").value(5));
    }

    @Test
    void addRuleGives201WithTheSavedRule() throws Exception {
        mvc.perform(post("/rules").contentType(MediaType.APPLICATION_JSON).content(HIGH_SETPOINT_RULE))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.name").value("High setpoint"))
                .andExpect(jsonPath("$.enabled").value(true));
    }

    @Test
    void sameRuleNameTwiceGives409() throws Exception {
        mvc.perform(post("/rules").contentType(MediaType.APPLICATION_JSON).content(HIGH_SETPOINT_RULE))
                .andExpect(status().isCreated());
        mvc.perform(post("/rules").contentType(MediaType.APPLICATION_JSON).content(HIGH_SETPOINT_RULE))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("CONFLICT"));
    }

    @Test
    void unknownOperatorGives400() throws Exception {
        mvc.perform(post("/rules").contentType(MediaType.APPLICATION_JSON)
                        .content(HIGH_SETPOINT_RULE.replace("\">\"", "\"=>\"")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("Unknown operator '=>'")));
    }

    @Test
    void unknownMetricGives400() throws Exception {
        mvc.perform(post("/rules").contentType(MediaType.APPLICATION_JSON)
                        .content(HIGH_SETPOINT_RULE.replace("setpoint\",\"operator", "setpiont\",\"operator")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("Unknown metric 'setpiont'")));
    }

    @Test
    void missingThresholdGives400() throws Exception {
        mvc.perform(post("/rules").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"X\",\"metric\":\"setpoint\",\"operator\":\">\",\"severity\":\"LOW\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("threshold is required"));
    }

    @Test
    void changeThresholdWithPut() throws Exception {
        mvc.perform(put("/rules/1").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"High temperature\",\"metric\":\"temperature\",\"operator\":\">\","
                                + "\"threshold\":27,\"durationMinutes\":5,\"severity\":\"MEDIUM\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.threshold").value(27.0));
    }

    @Test
    void unknownRuleGives404() throws Exception {
        mvc.perform(get("/rules/999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Rule 999 not found"));
    }

    @Test
    void nonNumericRuleIdGives400() throws Exception {
        mvc.perform(get("/rules/abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"));
    }

    @Test
    void leakMessageShowsUpInActiveAlarms() throws Exception {
        mvc.perform(post("/ingest/leak").contentType(MediaType.TEXT_PLAIN).content("LEAK-201|2026-12-08T10:15:00Z|1|3.6V"))
                .andExpect(status().isCreated());

        mvc.perform(get("/alarms").param("status", "active"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].ruleName").value("Water leak"))
                .andExpect(jsonPath("$[0].deviceId").value("LEAK-201"))
                .andExpect(jsonPath("$[0].status").value("ACTIVE"));
    }

    @Test
    void unknownAlarmStatusGives400() throws Exception {
        mvc.perform(get("/alarms").param("status", "OPEN"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("Unknown status 'OPEN'")));
    }

    @Test
    void unusedRuleCanBeDeleted() throws Exception {
        String body = mvc.perform(post("/rules").contentType(MediaType.APPLICATION_JSON).content(HIGH_SETPOINT_RULE))
                .andReturn().getResponse().getContentAsString();
        long id = readId(body);

        mvc.perform(delete("/rules/" + id)).andExpect(status().isNoContent());
        mvc.perform(get("/rules/" + id)).andExpect(status().isNotFound());
    }

    @Test
    void ruleWithAlarmsCannotBeDeleted() throws Exception {
        mvc.perform(post("/ingest/leak").contentType(MediaType.TEXT_PLAIN).content("LEAK-201|2026-12-08T10:15:00Z|1|3.6V"))
                .andExpect(status().isCreated());

        mvc.perform(delete("/rules/2"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(containsString("disable it instead")));
    }

    /** The top-level "id" of a JSON response. */
    @Test
    void renameToAnExistingRuleNameGives409AndKeepsTheRule() throws Exception {
        mvc.perform(put("/rules/1").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Water leak\",\"metric\":\"temperature\",\"operator\":\">\","
                                + "\"threshold\":28,\"durationMinutes\":5,\"severity\":\"MEDIUM\"}"))
                .andExpect(status().isConflict());

        mvc.perform(get("/rules/1")).andExpect(jsonPath("$.name").value("High temperature"));
    }

    @Test
    void disablingARuleOverHttpClearsItsAlarmAndNotesTheWorkOrder() throws Exception {
        mvc.perform(post("/ingest/leak").contentType(MediaType.TEXT_PLAIN).content("LEAK-201|2026-12-08T10:15:00Z|1|3.6V"))
                .andExpect(status().isCreated());

        mvc.perform(put("/rules/2").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Water leak\",\"metric\":\"leak\",\"operator\":\"=\","
                                + "\"threshold\":1,\"durationMinutes\":0,\"severity\":\"CRITICAL\",\"enabled\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(false));

        mvc.perform(get("/alarms").param("status", "active")).andExpect(jsonPath("$.length()").value(0));
        String list = mvc.perform(get("/work-orders")).andReturn().getResponse().getContentAsString();
        long workOrderId = ((Number) JsonPath.read(list, "$[0].id")).longValue();
        mvc.perform(get("/work-orders/" + workOrderId))
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andExpect(jsonPath("$.history[1].action").value("NOTE"))
                .andExpect(jsonPath("$.history[1].details").value(containsString("rule 'Water leak' was disabled")));
    }

    private long readId(String body) {
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }
}
