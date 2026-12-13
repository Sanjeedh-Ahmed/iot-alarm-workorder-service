package com.marinatower.reading.service;

import com.marinatower.TestcontainersConfiguration;
import com.marinatower.common.ErrorCode;
import com.marinatower.common.RESTException;
import com.marinatower.ingest.converter.FcuConverter;
import com.marinatower.reading.context.ReadingContext;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Saving readings against assets on a real MySQL (Testcontainers). Each test is rolled back. */
@SpringBootTest
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@Transactional
class ReadingServiceTest {

    private static final String FCU_MESSAGE = "{\"serial\":\"FCU-301\",\"time\":\"2026-12-08 10:15:00\",\"data\":\"01001A\"}";

    /** 2026-12-08 10:15 Gulf time = 06:15 UTC */
    private static final long EXPECTED_TTIME = Instant.parse("2026-12-08T06:15:00Z").toEpochMilli();

    @Autowired
    private ReadingService readingService;

    @Autowired
    private FcuConverter fcuConverter;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void fcuMessageIsStoredAsThreeReadingsAgainstItsAsset() {
        int stored = readingService.addReadings("fcu", fcuConverter.convert(FCU_MESSAGE));

        assertEquals(3, stored);
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT r.metric, r.value, r.unit, r.ttime FROM reading r JOIN asset a ON a.id = r.asset_id "
                        + "WHERE a.device_id = 'FCU-301' ORDER BY r.metric");
        assertThat(rows).extracting(row -> row.get("metric")).containsExactly("fan_state", "fault_code", "setpoint");
        assertThat(rows).extracting(row -> ((Number) row.get("value")).doubleValue()).containsExactly(1.0, 0.0, 26.0);
        assertEquals("°C", rows.get(2).get("unit"));
        assertThat(rows).extracting(row -> ((Number) row.get("ttime")).longValue()).containsOnly(EXPECTED_TTIME);
    }

    @Test
    void receivedTimeIsTheCurrentTime() {
        long before = System.currentTimeMillis();
        readingService.addReadings("fcu", fcuConverter.convert(FCU_MESSAGE));
        long after = System.currentTimeMillis();

        Long receivedTime = jdbcTemplate.queryForObject("SELECT MAX(received_time) FROM reading", Long.class);
        assertThat(receivedTime).isBetween(before, after);
    }

    @Test
    void unknownDeviceIsRejectedAndNothingIsStored() {
        List<ReadingContext> readings = List.of(new ReadingContext("FCU-999", EXPECTED_TTIME, "fan_state", 1, null));

        RESTException e = assertThrows(RESTException.class, () -> readingService.addReadings("fcu", readings));
        assertEquals(ErrorCode.VALIDATION_ERROR, e.getErrorCode());
        assertEquals("Unknown device 'FCU-999': it is not in the asset register", e.getMessage());
        assertEquals(0, jdbcTemplate.queryForObject("SELECT COUNT(*) FROM reading", Integer.class));
    }

    @Test
    void deviceSentToTheWrongEndpointIsRejected() {
        RESTException e = assertThrows(RESTException.class,
                () -> readingService.addReadings("leak", fcuConverter.convert(FCU_MESSAGE)));
        assertThat(e.getMessage()).contains("send its data to /ingest/fcu, not /ingest/leak");
        assertEquals(0, jdbcTemplate.queryForObject("SELECT COUNT(*) FROM reading", Integer.class));
    }
}
