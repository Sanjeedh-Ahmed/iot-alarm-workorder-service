package com.marinatower.modules.alarm.repo;

import com.marinatower.modules.alarm.AlarmConstants;
import com.marinatower.modules.alarm.context.AlarmContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;

/** SQL for the alarm table. */
@Repository
public class AlarmRepository {

    private static final String SELECT_ALARM =
            "SELECT al.id, al.rule_id, r.name AS rule_name, al.asset_id, a.device_id, al.severity, al.status, "
                    + "al.message, al.raised_time, al.cleared_time "
                    + "FROM alarm al "
                    + "JOIN alarm_rule r ON r.id = al.rule_id "
                    + "JOIN asset a ON a.id = al.asset_id ";

    private static final String ORDER_NEWEST_FIRST = "ORDER BY al.raised_time DESC, al.id DESC";

    private static final String INSERT_ALARM =
            "INSERT INTO alarm (rule_id, asset_id, severity, status, message, raised_time) VALUES (?, ?, ?, ?, ?, ?)";

    private static final String CLEAR_ALARM =
            "UPDATE alarm SET status = ?, cleared_time = ? WHERE id = ? AND status = ?";

    private final JdbcTemplate jdbcTemplate;

    public AlarmRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /** @return the ACTIVE alarm of this rule on this asset, or null if there is none */
    public AlarmContext getActiveAlarm(long ruleId, long assetId) {
        List<AlarmContext> alarms = jdbcTemplate.query(SELECT_ALARM + "WHERE al.rule_id = ? AND al.asset_id = ? AND al.status = ?",
                (resultSet, rowNum) -> toAlarm(resultSet), ruleId, assetId, AlarmConstants.Status.ACTIVE);
        return alarms.isEmpty() ? null : alarms.get(0);
    }

    /** @return the alarm, or null if it does not exist */
    public AlarmContext getAlarmById(long id) {
        List<AlarmContext> alarms = jdbcTemplate.query(SELECT_ALARM + "WHERE al.id = ?",
                (resultSet, rowNum) -> toAlarm(resultSet), id);
        return alarms.isEmpty() ? null : alarms.get(0);
    }

    /** Newest first. status null = every alarm. */
    public List<AlarmContext> getAlarms(String status) {
        if (status == null) {
            return jdbcTemplate.query(SELECT_ALARM + ORDER_NEWEST_FIRST, (resultSet, rowNum) -> toAlarm(resultSet));
        }
        return jdbcTemplate.query(SELECT_ALARM + "WHERE al.status = ? " + ORDER_NEWEST_FIRST,
                (resultSet, rowNum) -> toAlarm(resultSet), status);
    }

    /** Inserts an ACTIVE alarm and returns the new id. */
    public long addAlarm(AlarmContext alarm) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcTemplate.update(connection -> {
            PreparedStatement statement = connection.prepareStatement(INSERT_ALARM, Statement.RETURN_GENERATED_KEYS);
            statement.setLong(1, alarm.getRuleId());
            statement.setLong(2, alarm.getAssetId());
            statement.setString(3, alarm.getSeverity());
            statement.setString(4, AlarmConstants.Status.ACTIVE);
            statement.setString(5, alarm.getMessage());
            statement.setLong(6, alarm.getRaisedTime());
            return statement;
        }, keyHolder);
        return keyHolder.getKey().longValue();
    }

    /** ACTIVE -> CLEARED with the time it cleared. */
    public void clearAlarm(long alarmId, long clearedTime) {
        jdbcTemplate.update(CLEAR_ALARM, AlarmConstants.Status.CLEARED, clearedTime, alarmId, AlarmConstants.Status.ACTIVE);
    }

    /** Every ACTIVE alarm of a rule (used when the rule is disabled). */
    public List<AlarmContext> getActiveAlarmsOfRule(long ruleId) {
        return jdbcTemplate.query(SELECT_ALARM + "WHERE al.rule_id = ? AND al.status = ?",
                (resultSet, rowNum) -> toAlarm(resultSet), ruleId, AlarmConstants.Status.ACTIVE);
    }

    private AlarmContext toAlarm(ResultSet resultSet) throws SQLException {
        AlarmContext alarm = new AlarmContext();
        alarm.setId(resultSet.getLong("id"));
        alarm.setRuleId(resultSet.getLong("rule_id"));
        alarm.setRuleName(resultSet.getString("rule_name"));
        alarm.setAssetId(resultSet.getLong("asset_id"));
        alarm.setDeviceId(resultSet.getString("device_id"));
        alarm.setSeverity(resultSet.getString("severity"));
        alarm.setStatus(resultSet.getString("status"));
        alarm.setMessage(resultSet.getString("message"));
        alarm.setRaisedTime(resultSet.getLong("raised_time"));
        // cleared_time is NULL while ACTIVE: keep -1 then
        Long clearedTime = resultSet.getObject("cleared_time", Long.class);
        if (clearedTime != null) {
            alarm.setClearedTime(clearedTime);
        }
        return alarm;
    }
}
