package com.marinatower.modules.asset.repo;

import com.marinatower.modules.asset.context.AssetContext;
import com.marinatower.modules.asset.context.AssetTypeContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.util.List;

/** SQL for the asset table. (asset_type is simple CRUD and uses JPA: AssetTypeRepository.) */
@Repository
public class AssetRepository {

    private static final String SELECT_ASSET =
            "SELECT a.id, a.device_id, a.name, a.building_id, a.floor_id, a.room_id, "
                    + "t.id AS type_id, t.code, t.name AS type_name, t.device_id_prefix, t.ingest_type, "
                    + "b.name AS building_name, f.name AS floor_name, r.name AS room_name "
                    + "FROM asset a "
                    + "JOIN asset_type t ON t.id = a.asset_type_id "
                    + "JOIN building b ON b.id = a.building_id "
                    + "LEFT JOIN floor f ON f.id = a.floor_id "
                    + "LEFT JOIN room r ON r.id = a.room_id ";

    private static final String INSERT_ASSET =
            "INSERT INTO asset (device_id, asset_type_id, name, building_id, floor_id, room_id) VALUES (?, ?, ?, ?, ?, ?)";

    private static final String UPDATE_ASSET =
            "UPDATE asset SET name = ?, building_id = ?, floor_id = ?, room_id = ? WHERE id = ?";

    private static final String DELETE_ASSET = "DELETE FROM asset WHERE id = ?";

    private final JdbcTemplate jdbcTemplate;

    public AssetRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    // ------------------------------------------------------------------ asset

    public List<AssetContext> getAssets() {
        return jdbcTemplate.query(SELECT_ASSET + "ORDER BY a.id", (resultSet, rowNum) -> toAsset(resultSet));
    }

    /** @return the asset, or null if no asset has this device id */
    public AssetContext getAssetByDeviceId(String deviceId) {
        List<AssetContext> assets = jdbcTemplate.query(SELECT_ASSET + "WHERE a.device_id = ?",
                (resultSet, rowNum) -> toAsset(resultSet), deviceId);
        return assets.isEmpty() ? null : assets.get(0);
    }

    /** @return the asset, or null if it does not exist */
    public AssetContext getAssetById(long id) {
        List<AssetContext> assets = jdbcTemplate.query(SELECT_ASSET + "WHERE a.id = ?",
                (resultSet, rowNum) -> toAsset(resultSet), id);
        return assets.isEmpty() ? null : assets.get(0);
    }

    /** Inserts the asset (location already filled in) and returns the new id. */
    public long addAsset(AssetContext asset) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcTemplate.update(connection -> {
            PreparedStatement statement = connection.prepareStatement(INSERT_ASSET, Statement.RETURN_GENERATED_KEYS);
            statement.setString(1, asset.getDeviceId());
            statement.setLong(2, asset.getAssetType().getId());
            statement.setString(3, asset.getName());
            statement.setLong(4, asset.getBuildingId());
            statement.setObject(5, asset.getFloorId(), Types.BIGINT);
            statement.setObject(6, asset.getRoomId(), Types.BIGINT);
            return statement;
        }, keyHolder);
        return keyHolder.getKey().longValue();
    }

    /** Changes the name and location. */
    public void updateAsset(AssetContext asset) {
        jdbcTemplate.update(connection -> {
            PreparedStatement statement = connection.prepareStatement(UPDATE_ASSET);
            statement.setString(1, asset.getName());
            statement.setLong(2, asset.getBuildingId());
            statement.setObject(3, asset.getFloorId(), Types.BIGINT);
            statement.setObject(4, asset.getRoomId(), Types.BIGINT);
            statement.setLong(5, asset.getId());
            return statement;
        });
    }

    public void deleteAsset(long id) {
        jdbcTemplate.update(DELETE_ASSET, id);
    }

    // ------------------------------------------------------------------ helpers

    private AssetContext toAsset(ResultSet resultSet) throws SQLException {
        AssetTypeContext type = new AssetTypeContext();
        type.setId(resultSet.getLong("type_id"));
        type.setCode(resultSet.getString("code"));
        type.setName(resultSet.getString("type_name"));
        type.setDeviceIdPrefix(resultSet.getString("device_id_prefix"));
        type.setIngestType(resultSet.getString("ingest_type"));

        AssetContext asset = new AssetContext();
        asset.setId(resultSet.getLong("id"));
        asset.setDeviceId(resultSet.getString("device_id"));
        asset.setName(resultSet.getString("name"));
        asset.setAssetType(type);
        asset.setBuildingId(resultSet.getLong("building_id"));
        // getObject keeps SQL NULL as null; getLong would turn it into 0
        asset.setFloorId(resultSet.getObject("floor_id", Long.class));
        asset.setRoomId(resultSet.getObject("room_id", Long.class));

        String location = resultSet.getString("building_name");
        if (resultSet.getString("floor_name") != null) {
            location = location + " / " + resultSet.getString("floor_name");
        }
        if (resultSet.getString("room_name") != null) {
            location = location + " / " + resultSet.getString("room_name");
        }
        asset.setLocation(location);
        return asset;
    }
}
