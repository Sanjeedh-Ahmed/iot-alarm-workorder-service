package com.marinatower.modules.alarm.service;

import com.marinatower.TestcontainersConfiguration;
import com.marinatower.modules.alarm.AlarmConstants;
import com.marinatower.modules.alarm.context.AlarmContext;
import com.marinatower.modules.alarm.dto.AlarmRuleRequest;
import com.marinatower.reading.context.ReadingContext;
import com.marinatower.reading.service.ReadingService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * The rules engine end to end: readings go in through ReadingService (like POST /ingest),
 * alarms are checked in the alarm table. Real MySQL (Testcontainers); each test is rolled back.
 * Uses the 5 starting rules from data.sql.
 */
@SpringBootTest
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@Transactional
class AlarmServiceTest {

    private static final long WATER_LEAK_RULE_ID = 2;

    @Autowired
    private ReadingService readingService;

    @Autowired
    private AlarmService alarmService;

    @Autowired
    private AlarmRuleService alarmRuleService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    // ---------------------------------------------------------------- helpers

    /** Sends one reading, like a device would. time is UTC, e.g. "10:05". */
    private void sendReading(String deviceType, String deviceId, String metric, double value, String unit, String time) {
        long ttime = Instant.parse("2026-12-08T" + time + ":00Z").toEpochMilli();
        readingService.addReadings(deviceType, List.of(new ReadingContext(deviceId, ttime, metric, value, unit)));
    }

    private void sendLeak(double leakState, String time) {
        sendReading("leak", "LEAK-201", "leak", leakState, null, time);
    }

    private void sendTemperature(String deviceId, double temperature, String time) {
        sendReading("temperature", deviceId, "temperature", temperature, "°C", time);
    }

    private long toMillis(String time) {
        return Instant.parse("2026-12-08T" + time + ":00Z").toEpochMilli();
    }

    private List<AlarmContext> getAllAlarms() {
        return alarmService.getAlarms(null);
    }

    private List<AlarmContext> getActiveAlarms() {
        return alarmService.getAlarms(AlarmConstants.Status.ACTIVE);
    }

    // ---------------------------------------------------------------- water leak (no duration)

    @Test
    void waterLeakRaisesOneCriticalAlarm() {
        sendLeak(1, "10:05");

        List<AlarmContext> alarms = getAllAlarms();
        assertEquals(1, alarms.size());
        AlarmContext alarm = alarms.get(0);
        assertEquals("Water leak", alarm.getRuleName());
        assertEquals("LEAK-201", alarm.getDeviceId());
        assertEquals(AlarmConstants.Severity.CRITICAL, alarm.getSeverity());
        assertEquals(AlarmConstants.Status.ACTIVE, alarm.getStatus());
        assertEquals(toMillis("10:05"), alarm.getRaisedTime());
        assertEquals(-1, alarm.getClearedTime());
        assertEquals("Water leak on LEAK-201: leak 1 is equal to 1", alarm.getMessage());
    }

    @Test
    void dryLeakSensorRaisesNothing() {
        sendLeak(0, "10:05");

        assertThat(getAllAlarms()).isEmpty();
    }

    @Test
    void sameLeakSentThreeTimesGivesOneAlarm() {
        sendLeak(1, "10:05");
        sendLeak(1, "10:06");
        sendLeak(1, "10:07");

        assertEquals(1, getAllAlarms().size());
    }

    @Test
    void leakBackToDryClearsTheAlarmWithTheReadingTime() {
        sendLeak(1, "10:05");
        sendLeak(0, "10:10");

        List<AlarmContext> alarms = getAllAlarms();
        assertEquals(1, alarms.size());
        assertEquals(AlarmConstants.Status.CLEARED, alarms.get(0).getStatus());
        assertEquals(toMillis("10:10"), alarms.get(0).getClearedTime());
        assertThat(getActiveAlarms()).isEmpty();
    }

    @Test
    void newLeakAfterClearingRaisesANewAlarm() {
        sendLeak(1, "10:05");
        sendLeak(0, "10:10");
        sendLeak(1, "10:20");

        List<AlarmContext> alarms = getAllAlarms();   // newest first
        assertEquals(2, alarms.size());
        assertEquals(AlarmConstants.Status.ACTIVE, alarms.get(0).getStatus());
        assertEquals(toMillis("10:20"), alarms.get(0).getRaisedTime());
        assertEquals(AlarmConstants.Status.CLEARED, alarms.get(1).getStatus());
    }

    @Test
    void lateOlderReadingDoesNotClearTheAlarm() {
        sendLeak(1, "10:05");
        sendLeak(0, "10:00");   // arrives late: older than the 10:05 reading

        assertEquals(1, getActiveAlarms().size());
    }

    @Test
    void lateBadReadingDoesNotRaiseAnAlarmWhenANewerReadingIsNormal() {
        sendLeak(0, "10:00");
        sendLeak(0, "10:10");
        sendLeak(1, "10:05");   // arrives late: the floor was already dry again at 10:10

        assertThat(getAllAlarms()).isEmpty();
        assertEquals(3, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM reading WHERE asset_id = 3 AND metric = 'leak'", Integer.class),
                "the late reading is still stored");
    }

    // ---------------------------------------------------------------- high temperature (5 minutes)

    @Test
    void highTemperatureRaisesAnAlarmOnlyAfterFiveMinutes() {
        sendTemperature("TMP-101", 29.0, "10:00");
        sendTemperature("TMP-101", 29.3, "10:02");
        sendTemperature("TMP-101", 29.6, "10:04");
        assertThat(getAllAlarms()).as("hot for only 4 minutes").isEmpty();

        sendTemperature("TMP-101", 29.1, "10:05");

        List<AlarmContext> alarms = getAllAlarms();
        assertEquals(1, alarms.size());
        assertEquals(AlarmConstants.Severity.MEDIUM, alarms.get(0).getSeverity());
        assertEquals(toMillis("10:05"), alarms.get(0).getRaisedTime());
        assertEquals("High temperature on TMP-101: temperature 29.1 °C is above 28 °C for 5 min",
                alarms.get(0).getMessage());
    }

    @Test
    void normalTemperatureInBetweenRestartsTheFiveMinutes() {
        sendTemperature("TMP-101", 29.0, "10:00");
        sendTemperature("TMP-101", 27.0, "10:03");   // back to normal: the count restarts
        sendTemperature("TMP-101", 29.0, "10:06");
        sendTemperature("TMP-101", 29.0, "10:10");
        assertThat(getAllAlarms()).as("hot since 10:06 = only 4 minutes").isEmpty();

        sendTemperature("TMP-101", 29.0, "10:11");
        assertEquals(1, getAllAlarms().size());
    }

    @Test
    void lateReadingCanCompleteTheFiveMinutes() {
        sendTemperature("TMP-101", 25.0, "10:00");
        sendTemperature("TMP-101", 29.0, "10:06");
        assertThat(getAllAlarms()).as("hot since 10:06 only").isEmpty();

        sendTemperature("TMP-101", 29.0, "10:01");   // arrives late: now hot from 10:01 to 10:06

        List<AlarmContext> alarms = getAllAlarms();
        assertEquals(1, alarms.size());
        assertEquals(toMillis("10:06"), alarms.get(0).getRaisedTime(), "decided by the newest reading");
        assertEquals("High temperature on TMP-101: temperature 29 °C is above 28 °C for 5 min",
                alarms.get(0).getMessage());
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM work_order WHERE alarm_id = ?", Integer.class, alarms.get(0).getId()));
    }

    @Test
    void fiveMinutesUseReadingTimesNotArrivalTimes() {
        // Both readings arrive within milliseconds, but their device times are 5 minutes apart.
        sendTemperature("TMP-102", 30.0, "10:00");
        sendTemperature("TMP-102", 30.0, "10:05");

        assertEquals(1, getAllAlarms().size());
    }

    @Test
    void highTemperatureClearsWhenTheRoomCoolsDown() {
        sendTemperature("TMP-101", 29.0, "10:00");
        sendTemperature("TMP-101", 29.0, "10:05");
        sendTemperature("TMP-101", 27.5, "10:08");

        AlarmContext alarm = getAllAlarms().get(0);
        assertEquals(AlarmConstants.Status.CLEARED, alarm.getStatus());
        assertEquals(toMillis("10:08"), alarm.getClearedTime());
    }

    // ---------------------------------------------------------------- FCU fault and low battery

    @Test
    void fcuFaultCodeOtherThanZeroRaisesAHighAlarm() {
        sendReading("fcu", "FCU-301", "fault_code", 0, null, "10:00");
        assertThat(getAllAlarms()).isEmpty();

        sendReading("fcu", "FCU-301", "fault_code", 5, null, "10:01");

        AlarmContext alarm = getAllAlarms().get(0);
        assertEquals("FCU fault", alarm.getRuleName());
        assertEquals(AlarmConstants.Severity.HIGH, alarm.getSeverity());
        assertEquals("FCU fault on FCU-301: fault_code 5 is not equal to 0", alarm.getMessage());
    }

    @Test
    void lowBatteryWorksForBothSensorTypes() {
        sendReading("temperature", "TMP-101", "battery", 15, "%", "10:00");
        sendReading("leak", "LEAK-201", "battery_voltage", 2.9, "V", "10:00");
        sendReading("temperature", "TMP-102", "battery", 87, "%", "10:00");   // fine

        List<AlarmContext> alarms = getAllAlarms();
        assertEquals(2, alarms.size());
        assertThat(alarms).extracting(AlarmContext::getSeverity).containsOnly(AlarmConstants.Severity.LOW);
        assertThat(alarms).extracting(AlarmContext::getDeviceId).containsExactlyInAnyOrder("TMP-101", "LEAK-201");
    }

    @Test
    void oneAssetCanHaveTwoDifferentAlarmsAtOnce() {
        sendTemperature("TMP-101", 29.0, "10:00");
        sendTemperature("TMP-101", 29.0, "10:05");
        sendReading("temperature", "TMP-101", "battery", 15, "%", "10:05");

        assertThat(getActiveAlarms()).extracting(AlarmContext::getRuleName)
                .containsExactlyInAnyOrder("High temperature", "Low battery");
    }

    // ---------------------------------------------------------------- rules changed through the API

    @Test
    void newRuleWorksFromTheNextReading() {
        AlarmRuleRequest request = new AlarmRuleRequest();
        request.setName("High setpoint");
        request.setMetric("setpoint");
        request.setOperator(">");
        request.setThreshold(30.0);
        request.setSeverity("low");
        alarmRuleService.addRule(request);

        sendReading("fcu", "FCU-302", "setpoint", 32, "°C", "10:00");

        AlarmContext alarm = getAllAlarms().get(0);
        assertEquals("High setpoint", alarm.getRuleName());
        assertEquals("High setpoint on FCU-302: setpoint 32 °C is above 30 °C", alarm.getMessage());
    }

    @Test
    void disablingARuleClearsItsAlarmsAndStopsNewOnes() {
        sendLeak(1, "10:05");

        AlarmRuleRequest request = new AlarmRuleRequest();
        request.setName("Water leak");
        request.setMetric("leak");
        request.setOperator("=");
        request.setThreshold(1.0);
        request.setSeverity("CRITICAL");
        request.setEnabled(false);
        alarmRuleService.updateRule(WATER_LEAK_RULE_ID, request);

        assertThat(getActiveAlarms()).isEmpty();
        sendLeak(1, "10:06");
        assertThat(getActiveAlarms()).isEmpty();
    }

    // ---------------------------------------------------------------- database safety net

    @Test
    void databaseRejectsASecondActiveAlarmForTheSameRuleAndAsset() {
        String insert = "INSERT INTO alarm (rule_id, asset_id, severity, status, message, raised_time) "
                + "VALUES (2, 3, 'CRITICAL', ?, 'test', 1)";
        jdbcTemplate.update(insert, "CLEARED");
        jdbcTemplate.update(insert, "CLEARED");   // many cleared ones are fine (history)
        jdbcTemplate.update(insert, "ACTIVE");

        assertThrows(DuplicateKeyException.class, () -> jdbcTemplate.update(insert, "ACTIVE"));
    }
}
