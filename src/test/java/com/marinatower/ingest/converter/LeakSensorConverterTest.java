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

class LeakSensorConverterTest {

    private final LeakSensorConverter converter = new LeakSensorConverter();

    @Test
    void convertsAssignmentExample() {
        List<ReadingContext> readings = converter.convert("LEAK-201|2026-12-08T10:15:00Z|1|3.6V");

        long expected = Instant.parse("2026-12-08T10:15:00Z").toEpochMilli();
        assertThat(readings).usingRecursiveFieldByFieldElementComparator().containsExactly(
                new ReadingContext("LEAK-201", expected, "leak", 1, null),
                new ReadingContext("LEAK-201", expected, "battery_voltage", 3.6, "V"));
    }

    @Test
    void convertsOffsetTimestampToUtcAndDryState() {
        List<ReadingContext> readings = converter.convert(" LEAK-201 | 2026-12-08T14:15:00+04:00 | 0 | 2.9V \n");

        assertEquals(Instant.parse("2026-12-08T10:15:00Z").toEpochMilli(), readings.get(0).getTtime());
        assertEquals(0, readings.get(0).getValue());
        assertEquals(2.9, readings.get(1).getValue());
    }

    @Test
    void rejectsTooFewFields() {
        assertRejected("LEAK-201|2026-12-08T10:15:00Z|1", "got 3");
    }

    @Test
    void rejectsTooManyFields() {
        assertRejected("LEAK-201|2026-12-08T10:15:00Z|1|3.6V|extra", "got 5");
    }

    @Test
    void rejectsTrailingEmptyField() {
        assertRejected("LEAK-201|2026-12-08T10:15:00Z|1|3.6V|", "got 5");
    }

    @Test
    void rejectsTimestampWithoutZone() {
        assertRejected("LEAK-201|2026-12-08 10:15:00|1|3.6V", "Invalid timestamp");
    }

    @Test
    void rejectsInvalidLeakState() {
        assertRejected("LEAK-201|2026-12-08T10:15:00Z|2|3.6V", "Invalid leak state '2'");
    }

    @Test
    void rejectsInvalidVoltage() {
        assertRejected("LEAK-201|2026-12-08T10:15:00Z|1|high", "Invalid battery voltage");
    }

    @Test
    void rejectsEmptyBody() {
        assertRejected("", "empty");
    }

    private void assertRejected(String body, String expectedMessagePart) {
        RESTException e = assertThrows(RESTException.class, () -> converter.convert(body));
        assertEquals(ErrorCode.VALIDATION_ERROR, e.getErrorCode());
        assertTrue(e.getMessage().contains(expectedMessagePart),
                () -> "message '" + e.getMessage() + "' should contain '" + expectedMessagePart + "'");
    }
}
