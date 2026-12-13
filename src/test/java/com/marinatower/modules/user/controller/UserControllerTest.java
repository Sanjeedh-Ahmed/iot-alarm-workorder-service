package com.marinatower.modules.user.controller;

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

/** CRUD for /users over HTTP (MockMvc), on a real MySQL. Each test is rolled back. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, TestApiKeyConfiguration.class})
@Transactional
class UserControllerTest {

    @Autowired
    private MockMvc mvc;

    private String json(String body) {
        return body.replace('\'', '"');
    }

    @Test
    void createUpdateAndDeleteATechnician() throws Exception {
        String body = mvc.perform(post("/users").contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'name':'Sara','role':'technician','skill':'Electrical'}")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("TECHNICIAN"))
                .andReturn().getResponse().getContentAsString();
        long id = readId(body);

        mvc.perform(put("/users/" + id).contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'name':'Sara K','role':'TECHNICIAN','skill':'HVAC'}")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.skill").value("HVAC"));

        mvc.perform(delete("/users/" + id)).andExpect(status().isNoContent());
        mvc.perform(get("/users/" + id)).andExpect(status().isNotFound());
    }

    @Test
    void technicianNeedsASkill() throws Exception {
        mvc.perform(post("/users").contentType(MediaType.APPLICATION_JSON).content(json("{'name':'Sam','role':'TECHNICIAN'}")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("A technician needs a skill, e.g. HVAC"));
    }

    @Test
    void systemRoleCannotBeGiven() throws Exception {
        mvc.perform(post("/users").contentType(MediaType.APPLICATION_JSON).content(json("{'name':'Bot','role':'SYSTEM'}")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void systemUserCannotBeChangedOrDeleted() throws Exception {
        mvc.perform(delete("/users/1")).andExpect(status().isConflict());
        mvc.perform(put("/users/1").contentType(MediaType.APPLICATION_JSON).content(json("{'name':'X','role':'ADMIN'}")))
                .andExpect(status().isConflict());
    }

    @Test
    void duplicateNameGives409() throws Exception {
        mvc.perform(post("/users").contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'name':'Ravi','role':'TECHNICIAN','skill':'Plumbing'}")))
                .andExpect(status().isConflict());
    }

    @Test
    void renameToAnExistingNameGives409AndKeepsTheUser() throws Exception {
        mvc.perform(put("/users/3").contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'name':'Ravi','role':'TECHNICIAN','skill':'HVAC'}")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("A user named 'Ravi' already exists"));

        mvc.perform(get("/users/3"))
                .andExpect(jsonPath("$.name").value("Ahmed"))
                .andExpect(jsonPath("$.skill").value("HVAC"));
    }

    @Test
    void userOnAWorkOrderCannotBeDeleted() throws Exception {
        mvc.perform(post("/ingest/leak").contentType(MediaType.TEXT_PLAIN).content("LEAK-201|2026-12-08T10:15:00Z|1|3.6V"))
                .andExpect(status().isCreated());
        String list = mvc.perform(get("/work-orders")).andReturn().getResponse().getContentAsString();
        long workOrderId = ((Number) JsonPath.read(list, "$[0].id")).longValue();
        mvc.perform(post("/work-orders/" + workOrderId + "/assign").header("X-User-Id", 2)
                        .contentType(MediaType.APPLICATION_JSON).content(json("{'technicianId':4}")))
                .andExpect(status().isOk());

        mvc.perform(delete("/users/4"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("User 4 appears on work orders, so it cannot be deleted"));
        mvc.perform(get("/users/4")).andExpect(status().isOk()).andExpect(jsonPath("$.name").value("Ravi"));
    }

    /** The top-level "id" of a JSON response. */
    private long readId(String body) {
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }
}
