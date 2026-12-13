package com.marinatower.modules.location.controller;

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

import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** CRUD for /buildings, /floors, /rooms over HTTP (MockMvc), on a real MySQL. Each test is rolled back. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, TestApiKeyConfiguration.class})
@Transactional
class LocationControllerTest {

    @Autowired
    private MockMvc mvc;

    private String json(String body) {
        return body.replace('\'', '"');
    }

    @Test
    void seedLocationsAreListed() throws Exception {
        mvc.perform(get("/buildings")).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("Marina Tower"));
        mvc.perform(get("/floors").param("buildingId", "1")).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));
        mvc.perform(get("/rooms").param("floorId", "2")).andExpect(status().isOk())
                .andExpect(jsonPath("$[*].name").value(org.hamcrest.Matchers.contains("Office 201", "Server Room")));
    }

    @Test
    void createRenameAndDeleteABuildingFloorAndRoom() throws Exception {
        mvc.perform(post("/buildings").contentType(MediaType.APPLICATION_JSON).content(json("{'name':'Harbour View'}")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Harbour View"));
        long buildingId = idOf("/buildings", "Harbour View");

        mvc.perform(post("/floors").contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'buildingId':" + buildingId + ",'name':'Ground'}")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.buildingId").value(buildingId));
        long floorId = idOf("/floors", "Ground");

        mvc.perform(post("/rooms").contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'floorId':" + floorId + ",'name':'Lobby'}")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.buildingId").value(buildingId));
        long roomId = idOf("/rooms", "Lobby");

        mvc.perform(put("/rooms/" + roomId).contentType(MediaType.APPLICATION_JSON).content(json("{'name':'Main Lobby'}")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Main Lobby"));

        mvc.perform(delete("/buildings/" + buildingId))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(containsString("still has floors")));

        mvc.perform(delete("/rooms/" + roomId)).andExpect(status().isNoContent());
        mvc.perform(delete("/floors/" + floorId)).andExpect(status().isNoContent());
        mvc.perform(delete("/buildings/" + buildingId)).andExpect(status().isNoContent());
        mvc.perform(get("/buildings/" + buildingId)).andExpect(status().isNotFound());
    }

    @Test
    void roomWithAssetsCannotBeDeleted() throws Exception {
        mvc.perform(delete("/rooms/1"))   // Meeting Room A has TMP-101
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Room 1 still has assets; move or delete them first"));
    }

    @Test
    void duplicateFloorNameInTheSameBuildingGives409() throws Exception {
        mvc.perform(post("/floors").contentType(MediaType.APPLICATION_JSON).content(json("{'buildingId':1,'name':'Floor 1'}")))
                .andExpect(status().isConflict());
    }

    @Test
    void floorNeedsAnExistingBuilding() throws Exception {
        mvc.perform(post("/floors").contentType(MediaType.APPLICATION_JSON).content(json("{'buildingId':99,'name':'X'}")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Building 99 does not exist"));
    }

    @Test
    void floorCannotMoveToAnotherBuilding() throws Exception {
        mvc.perform(put("/floors/1").contentType(MediaType.APPLICATION_JSON).content(json("{'buildingId':5,'name':'Floor 1'}")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void blankNameGives400() throws Exception {
        mvc.perform(post("/buildings").contentType(MediaType.APPLICATION_JSON).content(json("{'name':'  '}")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("name is required"));
    }

    // ---------------------------------------------------------------- JPA (buildings/floors/rooms) + plain SQL (assets)

    @Test
    void renameToAnExistingNameGives409AndKeepsTheOldName() throws Exception {
        mvc.perform(post("/buildings").contentType(MediaType.APPLICATION_JSON).content(json("{'name':'Harbour View'}")))
                .andExpect(status().isCreated());
        long id = idOf("/buildings", "Harbour View");

        mvc.perform(put("/buildings/" + id).contentType(MediaType.APPLICATION_JSON).content(json("{'name':'Marina Tower'}")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("A building named 'Marina Tower' already exists"));

        mvc.perform(get("/buildings/" + id)).andExpect(jsonPath("$.name").value("Harbour View"));
    }

    @Test
    void renameToItsOwnNameIsAllowed() throws Exception {
        mvc.perform(put("/rooms/1").contentType(MediaType.APPLICATION_JSON).content(json("{'name':'Meeting Room A'}")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Meeting Room A"));
    }

    @Test
    void newFloorCanTakeAnAssetAtOnceAndIsProtectedWhileInUse() throws Exception {
        mvc.perform(post("/floors").contentType(MediaType.APPLICATION_JSON).content(json("{'buildingId':1,'name':'Floor 3'}")))
                .andExpect(status().isCreated());
        long floorId = idOf("/floors", "Floor 3");

        // The floor is saved with JPA; the asset insert is plain SQL and must see it straight away.
        String body = mvc.perform(post("/assets").contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'deviceId':'TMP-301','assetTypeId':1,'name':'Floor 3 sensor','floorId':" + floorId + "}")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.location").value("Marina Tower / Floor 3"))
                .andReturn().getResponse().getContentAsString();
        long assetId = ((Number) JsonPath.read(body, "$.id")).longValue();

        mvc.perform(delete("/floors/" + floorId))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Floor " + floorId + " still has rooms or assets; delete those first"));

        // After the refused delete, the same transaction still works normally.
        mvc.perform(delete("/assets/" + assetId)).andExpect(status().isNoContent());
        mvc.perform(delete("/floors/" + floorId)).andExpect(status().isNoContent());
        mvc.perform(get("/floors/" + floorId)).andExpect(status().isNotFound());
    }

    /** id of the item with this name, from the GET list */
    private long idOf(String listUrl, String name) throws Exception {
        String body = mvc.perform(get(listUrl)).andReturn().getResponse().getContentAsString();
        List<Number> ids = JsonPath.read(body, "$[?(@.name == '" + name + "')].id");
        return ids.get(0).longValue();
    }
}
