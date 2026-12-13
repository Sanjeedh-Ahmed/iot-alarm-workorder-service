package com.marinatower.modules.asset.controller;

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

/** CRUD for /assets and /asset-types over HTTP (MockMvc), on a real MySQL. Each test is rolled back. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, TestApiKeyConfiguration.class})
@Transactional
class AssetControllerTest {

    @Autowired
    private MockMvc mvc;

    private String json(String body) {
        return body.replace('\'', '"');
    }

    @Test
    void assetsAreListedWithTheirLocation() throws Exception {
        mvc.perform(get("/assets"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(5))
                .andExpect(jsonPath("$[2].deviceId").value("LEAK-201"))
                .andExpect(jsonPath("$[2].location").value("Marina Tower / Floor 1 / Pantry"))
                .andExpect(jsonPath("$[2].assetType.id").value(2))
                .andExpect(jsonPath("$[2].assetType.code").value("LEAK"));
    }

    @Test
    void createMoveAndDeleteAnAsset() throws Exception {
        String body = mvc.perform(post("/assets").contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'deviceId':'TMP-103','assetTypeId':1,'name':'Lobby sensor','floorId':1}")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.assetType.code").value("TEMPERATURE"))
                .andExpect(jsonPath("$.location").value("Marina Tower / Floor 1"))
                .andReturn().getResponse().getContentAsString();
        long id = readId(body);

        mvc.perform(put("/assets/" + id).contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'name':'Server room sensor','roomId':4}")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Server room sensor"))
                .andExpect(jsonPath("$.location").value("Marina Tower / Floor 2 / Server Room"));

        mvc.perform(delete("/assets/" + id)).andExpect(status().isNoContent());
        mvc.perform(get("/assets/" + id)).andExpect(status().isNotFound());
    }

    @Test
    void deviceIdCannotChange() throws Exception {
        mvc.perform(put("/assets/1").contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'deviceId':'TMP-999','name':'x','roomId':1}")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("deviceId cannot be changed")));
    }

    @Test
    void assetWithReadingsCannotBeDeleted() throws Exception {
        mvc.perform(post("/ingest/leak").contentType(MediaType.TEXT_PLAIN).content("LEAK-201|2026-12-08T10:15:00Z|0|3.6V"))
                .andExpect(status().isCreated());

        mvc.perform(delete("/assets/3"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(containsString("has readings")));
    }

    @Test
    void assetTypeCrud() throws Exception {
        String body = mvc.perform(post("/asset-types").contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'code':'TEMP_V2','name':'Temperature sensor v2','deviceIdPrefix':'TV2-','ingestType':'temperature'}")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.code").value("TEMP_V2"))
                .andExpect(jsonPath("$.ingestType").value("temperature"))
                .andReturn().getResponse().getContentAsString();
        long id = readId(body);

        mvc.perform(get("/asset-types/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("TEMP_V2"));

        mvc.perform(put("/asset-types/" + id).contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'name':'Room temperature sensor v2'}")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Room temperature sensor v2"));

        mvc.perform(delete("/asset-types/" + id)).andExpect(status().isNoContent());
        mvc.perform(get("/asset-types/" + id)).andExpect(status().isNotFound());
    }

    @Test
    void unknownAssetTypeIdGives404() throws Exception {
        mvc.perform(get("/asset-types/999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Asset type 999 not found"));
        mvc.perform(put("/asset-types/999").contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'name':'x'}")))
                .andExpect(status().isNotFound());
        mvc.perform(delete("/asset-types/999")).andExpect(status().isNotFound());
    }

    @Test
    void assetTypeCodeCannotChange() throws Exception {
        mvc.perform(put("/asset-types/3").contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'code':'FCU_NEW','name':'FCU controller'}")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("code cannot be changed"));
    }

    @Test
    void assetWithAnUnknownAssetTypeIdGives404() throws Exception {
        mvc.perform(post("/assets").contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'deviceId':'TMP-104','assetTypeId':999,'name':'x','floorId':1}")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Asset type 999 not found"));
    }

    @Test
    void assetWithoutAnAssetTypeIdGives400() throws Exception {
        mvc.perform(post("/assets").contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'deviceId':'TMP-104','name':'x','floorId':1}")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("assetTypeId is required"));
    }

    @Test
    void assetTypeNeedsAKnownIngestType() throws Exception {
        mvc.perform(post("/asset-types").contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'code':'CO2','name':'CO2 sensor','deviceIdPrefix':'CO2-','ingestType':'co2'}")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("Unknown ingestType 'co2'")));
    }

    @Test
    void assetTypeInUseCannotBeDeleted() throws Exception {
        mvc.perform(delete("/asset-types/3"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(containsString("still used by assets")));
    }

    @Test
    void assetTypeWithAnExistingCodeGives409AndKeepsTheOriginal() throws Exception {
        mvc.perform(post("/asset-types").contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'code':'FCU','name':'Other FCU','deviceIdPrefix':'OFCU-','ingestType':'fcu'}")))
                .andExpect(status().isConflict());

        mvc.perform(get("/asset-types/3"))
                .andExpect(jsonPath("$.code").value("FCU"))
                .andExpect(jsonPath("$.name").value("FCU controller"))
                .andExpect(jsonPath("$.deviceIdPrefix").value("FCU-"));
    }

    @Test
    void assetTypeWithAnExistingPrefixGives409() throws Exception {
        mvc.perform(post("/asset-types").contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'code':'FCU_V2','name':'FCU v2','deviceIdPrefix':'FCU-','ingestType':'fcu'}")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(containsString("prefix 'FCU-' already exists")));
        mvc.perform(get("/asset-types"))
                .andExpect(jsonPath("$.length()").value(3));
    }

    /** The top-level "id" of a JSON response. */
    private long readId(String body) {
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }
}
