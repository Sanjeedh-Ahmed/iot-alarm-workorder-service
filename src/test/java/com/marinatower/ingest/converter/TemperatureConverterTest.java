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

class TemperatureConverterTest {

    private final TemperatureConverter converter = new TemperatureConverter();

    @Test
    void convertsAssignmentExample() {
        List<ReadingContext> readings = converter.convert("{ \"devId\": \"TMP-101\", \"ts\": 1765000000, \"t\": 29.4, \"bat\": 87 }");

        long expected = Instant.parse("2025-12-06T05:46:40Z").toEpochMilli();
        assertThat(readings).usingRecursiveFieldByFieldElementComparator().containsExactly(
                new ReadingContext("TMP-101", expected, "temperature", 29.4, "°C"),
                new ReadingContext("TMP-101", expected, "battery", 87, "%"));
    }

    @Test
    void rejectsMalformedJson() {
        assertRejected("{\"devId\": \"TMP-101\", \"ts\": ", "Malformed JSON");
    }

    @Test
    void rejectsTrailingGarbage() {
        assertRejected("{\"devId\":\"TMP-101\",\"ts\":1765000000,\"t\":29.4,\"bat\":87} extra", "Malformed JSON");
    }

    @Test
    void rejectsEmptyBody() {
        assertRejected("   ", "empty");
        assertThrows(RESTException.class, () -> converter.convert(null));
    }

    @Test
    void rejectsJsonArray() {
        assertRejected("[1,2,3]", "Expected a JSON object");
    }

    @Test
    void rejectsMissingField() {
        assertRejected("{\"devId\":\"TMP-101\",\"ts\":1765000000,\"t\":29.4}", "Missing required field 'bat'");
    }

    @Test
    void rejectsTemperatureSentAsString() {
        assertRejected("{\"devId\":\"TMP-101\",\"ts\":1765000000,\"t\":\"29.4\",\"bat\":87}", "'t' must be a number");
    }

    @Test
    void rejectsMillisecondTimestamp() {
        assertRejected("{\"devId\":\"TMP-101\",\"ts\":1765000000000,\"t\":29.4,\"bat\":87}", "milliseconds");
    }

    @Test
    void rejectsFractionalTimestamp() {
        assertRejected("{\"devId\":\"TMP-101\",\"ts\":1765000000.5,\"t\":29.4,\"bat\":87}", "whole number");
    }

    @Test
    void rejectsBatteryOutOfRange() {
        assertRejected("{\"devId\":\"TMP-101\",\"ts\":1765000000,\"t\":29.4,\"bat\":150}", "'bat' out of range");
    }

    @Test
    void rejectsInvalidDeviceId() {
        assertRejected("{\"devId\":\"TMP 101; DROP\",\"ts\":1765000000,\"t\":29.4,\"bat\":87}", "not a valid device id");
    }

    @Test
    void rejectsDuplicateKeys() {
        assertRejected("{\"devId\":\"TMP-101\",\"t\":1,\"ts\":1765000000,\"t\":29.4,\"bat\":87}", "Malformed JSON");
    }

    private void assertRejected(String body, String expectedMessagePart) {
        RESTException e = assertThrows(RESTException.class, () -> converter.convert(body));
        assertEquals(ErrorCode.VALIDATION_ERROR, e.getErrorCode());
        assertTrue(e.getMessage().contains(expectedMessagePart),
                () -> "message '" + e.getMessage() + "' should contain '" + expectedMessagePart + "'");
    }
}
