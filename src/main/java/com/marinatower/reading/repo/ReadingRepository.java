package com.marinatower.reading.repo;

import com.marinatower.modules.alarm.NumberOperator;
import com.marinatower.reading.context.ReadingContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.List;

/** SQL for the reading table. */
@Repository
public class ReadingRepository {

    private static final String INSERT_READING =
            "INSERT INTO reading (asset_id, metric, value, unit, ttime, received_time) VALUES (?, ?, ?, ?, ?, ?)";

    // The newest reading of one metric of one asset (by device time)
    private static final String SELECT_LATEST_READING =
            "SELECT r.id, r.asset_id, a.device_id, r.metric, r.value, r.unit, r.ttime, r.received_time "
                    + "FROM reading r JOIN asset a ON a.id = r.asset_id "
                    + "WHERE r.asset_id = ? AND r.metric = ? "
                    + "ORDER BY r.ttime DESC, r.id DESC LIMIT 1";

    // {operator} is replaced with a NumberOperator symbol (a fixed enum value, never user text)
    private static final String SELECT_LAST_NORMAL_TTIME =
            "SELECT MAX(ttime) FROM reading WHERE asset_id = ? AND metric = ? AND ttime <= ? "
                    + "AND NOT (value {operator} ?)";

    private static final String SELECT_FIRST_TTIME_AFTER =
            "SELECT MIN(ttime) FROM reading WHERE asset_id = ? AND metric = ? AND ttime > ? AND ttime <= ?";

    private static final String SELECT_READINGS =
            "SELECT r.id, r.asset_id, a.device_id, r.metric, r.value, r.unit, r.ttime, r.received_time "
                    + "FROM reading r JOIN asset a ON a.id = r.asset_id "
                    + "WHERE r.asset_id = ? AND r.ttime >= ? AND r.ttime <= ? "
                    + "ORDER BY r.ttime DESC, r.id DESC LIMIT ?";

    // The newest row of every metric (ROW_NUMBER = 1 per metric, newest first)
    private static final String SELECT_LATEST_PER_METRIC =
            "SELECT id, asset_id, device_id, metric, value, unit, ttime, received_time FROM ("
                    + "SELECT r.id, r.asset_id, a.device_id, r.metric, r.value, r.unit, r.ttime, r.received_time, "
                    + "ROW_NUMBER() OVER (PARTITION BY r.metric ORDER BY r.ttime DESC, r.id DESC) AS row_number_in_metric "
                    + "FROM reading r JOIN asset a ON a.id = r.asset_id WHERE r.asset_id = ?"
                    + ") latest WHERE row_number_in_metric = 1 ORDER BY metric";

    private final JdbcTemplate jdbcTemplate;

    public ReadingRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /** Inserts all readings in one batch. assetId and receivedTime must already be set. */
    public void addReadings(List<ReadingContext> readings) {
        jdbcTemplate.batchUpdate(INSERT_READING, readings, readings.size(), (statement, reading) -> {
            statement.setLong(1, reading.getAssetId());
            statement.setString(2, reading.getMetric());
            statement.setDouble(3, reading.getValue());
            statement.setObject(4, reading.getUnit(), Types.VARCHAR);
            statement.setLong(5, reading.getTtime());
            statement.setLong(6, reading.getReceivedTime());
        });
    }

    /** @return the newest reading (highest device time) of this asset + metric, or null if there are none */
    public ReadingContext getLatestReading(long assetId, String metric) {
        List<ReadingContext> readings = jdbcTemplate.query(SELECT_LATEST_READING,
                (resultSet, rowNum) -> toReading(resultSet), assetId, metric);
        return readings.isEmpty() ? null : readings.get(0);
    }

    /**
     * Since when has "value [operator] threshold" held without a break, up to uptoTtime?
     * Example: 27, 29, 29.5, 29.1 at 09:58, 10:00, 10:02, 10:05 with "> 28" -> 10:00.
     *
     * @return the ttime of the first reading of the unbroken run, or null if the latest one does not match
     */
    public Long getBreachStartTime(long assetId, String metric, NumberOperator operator, double threshold, long uptoTtime) {
        // 1. the last reading that did NOT match (the last "normal" one)
        String lastNormalSql = SELECT_LAST_NORMAL_TTIME.replace("{operator}", operator.getSymbol());
        Long lastNormalTtime = jdbcTemplate.queryForObject(lastNormalSql, Long.class, assetId, metric, uptoTtime, threshold);
        if (lastNormalTtime == null) {
            lastNormalTtime = -1L;   // never normal: the run starts at the very first reading
        }
        // 2. the first reading after it: where the unbroken run starts
        return jdbcTemplate.queryForObject(SELECT_FIRST_TTIME_AFTER, Long.class, assetId, metric, lastNormalTtime, uptoTtime);
    }

    /** Readings of one asset with fromTime <= ttime <= toTime, newest first, at most maxRows. */
    public List<ReadingContext> getReadings(long assetId, long fromTime, long toTime, int maxRows) {
        return jdbcTemplate.query(SELECT_READINGS, (resultSet, rowNum) -> toReading(resultSet),
                assetId, fromTime, toTime, maxRows);
    }

    /** The latest reading of each metric of one asset. */
    public List<ReadingContext> getLatestReadings(long assetId) {
        return jdbcTemplate.query(SELECT_LATEST_PER_METRIC, (resultSet, rowNum) -> toReading(resultSet), assetId);
    }

    private ReadingContext toReading(ResultSet resultSet) throws SQLException {
        ReadingContext reading = new ReadingContext();
        reading.setId(resultSet.getLong("id"));
        reading.setAssetId(resultSet.getLong("asset_id"));
        reading.setDeviceId(resultSet.getString("device_id"));
        reading.setMetric(resultSet.getString("metric"));
        reading.setValue(resultSet.getDouble("value"));
        reading.setUnit(resultSet.getString("unit"));
        reading.setTtime(resultSet.getLong("ttime"));
        reading.setReceivedTime(resultSet.getLong("received_time"));
        return reading;
    }
}
