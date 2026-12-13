package com.marinatower.ingest.converter;

import com.marinatower.common.DateTimeUtil;
import com.marinatower.ingest.IngestConstants;
import com.marinatower.reading.ReadingConstants.Metrics;
import com.marinatower.reading.ReadingConstants.Units;
import com.marinatower.reading.context.ReadingContext;
import org.springframework.stereotype.Component;

import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.List;

/**
 * Vendor B, water leak sensor (plain text, pipe separated).
 * LEAK-201|2026-12-08T10:15:00Z|1|3.6V
 * = device id | ISO time with zone | leak state (1 = leak, 0 = dry) | battery voltage
 */
@Component
public class LeakSensorConverter implements DeviceConverter {

    private static final String SEPARATOR = "\\|";
    private static final int FIELD_COUNT = 4;
    private static final String VOLTAGE_PATTERN = "\\d+(\\.\\d+)?\\s*[Vv]";

    @Override
    public String getDeviceType() {
        return IngestConstants.DeviceType.LEAK;
    }

    @Override
    public List<ReadingContext> convert(String rawBody) {
        String body = IngestUtil.validateBodyNotEmpty(rawBody);

        // -1 keeps empty trailing fields, so "a|b|c|" counts as 4 fields
        String[] fields = body.split(SEPARATOR, -1);
        if (fields.length != FIELD_COUNT) {
            throw IngestUtil.createValidationException("Expected " + FIELD_COUNT
                    + " fields separated by '|' (deviceId|timestamp|leakState|battery), got " + fields.length);
        }

        String deviceId = fields[0].trim();
        IngestUtil.validateDeviceId(deviceId, "deviceId");

        long ttime = convertIsoTimeToUtcMillis(fields[1].trim());
        double leakState = parseLeakState(fields[2].trim());
        double voltage = parseBatteryVoltage(fields[3].trim());

        return List.of(
                new ReadingContext(deviceId, ttime, Metrics.LEAK, leakState, null),
                new ReadingContext(deviceId, ttime, Metrics.BATTERY_VOLTAGE, voltage, Units.VOLT));
    }

    /** "2026-12-08T10:15:00Z" or "...+04:00" to UTC millis. A time without zone is rejected. */
    private long convertIsoTimeToUtcMillis(String value) {
        try {
            return DateTimeUtil.convertToUtcMillis(OffsetDateTime.parse(value));
        } catch (DateTimeParseException e) {
            throw IngestUtil.createValidationException("Invalid timestamp '" + value
                    + "': expected ISO-8601 with time zone, e.g. 2026-12-08T10:15:00Z");
        }
    }

    /** "1" -> 1 (leak), "0" -> 0 (dry) */
    private double parseLeakState(String value) {
        if ("1".equals(value)) {
            return 1;
        }
        if ("0".equals(value)) {
            return 0;
        }
        throw IngestUtil.createValidationException("Invalid leak state '" + value + "': expected 1 (leak) or 0 (dry)");
    }

    /** "3.6V" -> 3.6 */
    private double parseBatteryVoltage(String value) {
        if (!value.matches(VOLTAGE_PATTERN)) {
            throw IngestUtil.createValidationException("Invalid battery voltage '" + value + "': expected a value like 3.6V");
        }
        double voltage = Double.parseDouble(value.replaceAll("[Vv\\s]", ""));
        IngestUtil.validateValueInRange("battery", voltage, 0, 10);
        return voltage;
    }
}
