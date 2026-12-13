package com.marinatower.ingest.converter;

import com.marinatower.reading.context.ReadingContext;

import com.marinatower.common.ErrorCode;
import com.marinatower.common.RESTException;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FcuConverterTest {

    private final FcuConverter converter = new FcuConverter();

    @Test
    void convertsAssignmentExampleAndShiftsGulfTimeToUtc() {
        List<ReadingContext> readings = converter.convert(
                "{ \"serial\": \"FCU-301\", \"time\": \"2026-12-08 10:15:00\", \"data\": \"01001A\" }");

        long expected = Instant.parse("2026-12-08T06:15:00Z").toEpochMilli();
        assertThat(readings).usingRecursiveFieldByFieldElementComparator().containsExactly(
                new ReadingContext("FCU-301", expected, "fan_state", 1, null),
                new ReadingContext("FCU-301", expected, "fault_code", 0, null),
                new ReadingContext("FCU-301", expected, "setpoint", 26, "°C"));
    }

    @Test
    void decodesFaultAndLowercaseHex() {
        List<ReadingContext> readings = converter.convert(
                "{\"serial\":\"FCU-302\",\"time\":\"2026-12-08 00:30:00\",\"data\":\"00e718\"}");

        assertEquals(Instant.parse("2026-12-07T20:30:00Z").toEpochMilli(), readings.get(0).getTtime());
        assertEquals(0, readings.get(0).getValue());    // fan off
        assertEquals(0xE7, readings.get(1).getValue()); // fault 231
        assertEquals(24, readings.get(2).getValue());   // 0x18
    }

    @Test
    void rejectsInvalidHex() {
        assertRejected("{\"serial\":\"FCU-301\",\"time\":\"2026-12-08 10:15:00\",\"data\":\"ZZ001A\"}", "3 bytes of hex");
    }

    @Test
    void rejectsWrongHexLength() {
        assertRejected("{\"serial\":\"FCU-301\",\"time\":\"2026-12-08 10:15:00\",\"data\":\"01001\"}", "3 bytes of hex");
        assertRejected("{\"serial\":\"FCU-301\",\"time\":\"2026-12-08 10:15:00\",\"data\":\"01001A00\"}", "3 bytes of hex");
    }

    @Test
    void rejectsBadFanStateByte() {
        assertRejected("{\"serial\":\"FCU-301\",\"time\":\"2026-12-08 10:15:00\",\"data\":\"05001A\"}", "Invalid fan state byte '05'");
    }

    @Test
    void rejectsBadTime() {
        assertRejected("{\"serial\":\"FCU-301\",\"time\":\"08/12/2026 10:15\",\"data\":\"01001A\"}", "Invalid time");
    }

    @Test
    void rejectsImpossibleDate() {
        assertRejected("{\"serial\":\"FCU-301\",\"time\":\"2026-02-30 10:15:00\",\"data\":\"01001A\"}", "Invalid time");
    }

    @Test
    void rejectsMissingData() {
        assertRejected("{\"serial\":\"FCU-301\",\"time\":\"2026-12-08 10:15:00\"}", "Missing required field 'data'");
    }

    @Test
    void rejectsMalformedJson() {
        assertRejected("{serial: FCU-301}", "Malformed JSON");
    }

    private void assertRejected(String body, String expectedMessagePart) {
        RESTException e = assertThrows(RESTException.class, () -> converter.convert(body));
        assertEquals(ErrorCode.VALIDATION_ERROR, e.getErrorCode());
        assertTrue(e.getMessage().contains(expectedMessagePart),
                () -> "message '" + e.getMessage() + "' should contain '" + expectedMessagePart + "'");
    }
}
