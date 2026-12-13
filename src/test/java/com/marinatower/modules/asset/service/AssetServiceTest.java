package com.marinatower.modules.asset.service;

import com.marinatower.TestcontainersConfiguration;
import com.marinatower.common.ErrorCode;
import com.marinatower.common.RESTException;
import com.marinatower.modules.asset.context.AssetContext;
import com.marinatower.modules.asset.dto.AssetRequest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Asset register on a real MySQL (Testcontainers) with the seed data. Each test is rolled back. */
@SpringBootTest
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@Transactional
class AssetServiceTest {

    /** Seeded asset type ids (data.sql). */
    private static final long TEMPERATURE_TYPE = 1;
    private static final long LEAK_TYPE = 2;
    private static final long FCU_TYPE = 3;

    // Seed ids from data.sql
    private static final long MARINA_TOWER = 1;
    private static final long FLOOR_2 = 2;
    private static final long OFFICE_201 = 3;

    @Autowired
    private AssetService assetService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void seedDataHasTheFiveDevicesInTheirRooms() {
        assertEquals(5, jdbcTemplate.queryForObject("SELECT COUNT(*) FROM asset", Integer.class));

        AssetContext fcu = assetService.getAssetByDeviceId("FCU-301");
        assertEquals("FCU", fcu.getAssetType().getCode());
        assertEquals("fcu", fcu.getAssetType().getIngestType());
        assertEquals(OFFICE_201, fcu.getRoomId());
        assertEquals(FLOOR_2, fcu.getFloorId());
        assertEquals(MARINA_TOWER, fcu.getBuildingId());
    }

    @Test
    void unknownDeviceIdReturnsNull() {
        assertThat(assetService.getAssetByDeviceId("FCU-999")).isNull();
    }

    @Test
    void mappedToRoomFillsFloorAndBuilding() {
        AssetRequest request = newRequest("TMP-103", TEMPERATURE_TYPE);
        request.setRoomId(OFFICE_201);

        AssetContext asset = assetService.addAsset(request);

        assertEquals(OFFICE_201, asset.getRoomId());
        assertEquals(FLOOR_2, asset.getFloorId());
        assertEquals(MARINA_TOWER, asset.getBuildingId());
    }

    @Test
    void mappedToFloorFillsBuilding() {
        AssetRequest request = newRequest("FCU-303", FCU_TYPE);
        request.setFloorId(FLOOR_2);

        AssetContext asset = assetService.addAsset(request);

        assertEquals(FLOOR_2, asset.getFloorId());
        assertEquals(MARINA_TOWER, asset.getBuildingId());
        assertThat(asset.getRoomId()).isNull();
    }

    @Test
    void mappedToBuildingSetsOnlyBuilding() {
        AssetRequest request = newRequest("LEAK-202", LEAK_TYPE);
        request.setBuildingId(MARINA_TOWER);

        AssetContext asset = assetService.addAsset(request);

        assertEquals(MARINA_TOWER, asset.getBuildingId());
        assertThat(asset.getFloorId()).isNull();
        assertThat(asset.getRoomId()).isNull();
    }

    @Test
    void deviceIdMustStartWithTheTypePrefix() {
        AssetRequest request = newRequest("TMP-500", LEAK_TYPE);
        request.setRoomId(OFFICE_201);

        assertError(request, ErrorCode.VALIDATION_ERROR, "must start with 'LEAK-'");
    }

    @Test
    void exactlyOneLevelMustBeChosen() {
        AssetRequest twoLevels = newRequest("TMP-501", TEMPERATURE_TYPE);
        twoLevels.setBuildingId(MARINA_TOWER);
        twoLevels.setFloorId(FLOOR_2);
        assertError(twoLevels, ErrorCode.VALIDATION_ERROR, "exactly one");

        AssetRequest noLevel = newRequest("TMP-502", TEMPERATURE_TYPE);
        assertError(noLevel, ErrorCode.VALIDATION_ERROR, "exactly one");
    }

    @Test
    void nameLongerThan100CharactersIsRejected() {
        AssetRequest request = newRequest("TMP-504", TEMPERATURE_TYPE);
        request.setName("x".repeat(101));
        request.setRoomId(OFFICE_201);

        assertError(request, ErrorCode.VALIDATION_ERROR, "at most 100");
    }

    @Test
    void unknownRoomIsNotFound() {
        AssetRequest request = newRequest("TMP-503", TEMPERATURE_TYPE);
        request.setRoomId(999L);

        assertError(request, ErrorCode.RESOURCE_NOT_FOUND, "Room 999 not found");
    }

    @Test
    void unknownAssetTypeIsRejected() {
        AssetRequest request = newRequest("HUM-1", 99L);
        request.setRoomId(OFFICE_201);

        assertError(request, ErrorCode.RESOURCE_NOT_FOUND, "Asset type 99 not found");
    }

    @Test
    void duplicateDeviceIdIsAConflict() {
        AssetRequest request = newRequest("FCU-301", FCU_TYPE);
        request.setRoomId(OFFICE_201);

        assertError(request, ErrorCode.CONFLICT, "already exists");
    }

    @Test
    void databaseRejectsAnAssetWhoseRoomIsOnAnotherFloor() {
        // Room 3 is on floor 2, so floor 1 is inconsistent: MySQL refuses it (fk_asset_room)
        String sql = "INSERT INTO asset (device_id, asset_type_id, name, building_id, floor_id, room_id) "
                + "VALUES ('TMP-999', 1, 'x', 1, 1, 3)";
        assertThrows(DataIntegrityViolationException.class, () -> jdbcTemplate.update(sql));
    }

    private AssetRequest newRequest(String deviceId, long assetTypeId) {
        AssetRequest request = new AssetRequest();
        request.setDeviceId(deviceId);
        request.setAssetTypeId(assetTypeId);
        request.setName("Test asset");
        return request;
    }

    private void assertError(AssetRequest request, ErrorCode expectedCode, String expectedMessagePart) {
        RESTException e = assertThrows(RESTException.class, () -> assetService.addAsset(request));
        assertEquals(expectedCode, e.getErrorCode());
        assertThat(e.getMessage()).contains(expectedMessagePart);
    }
}
