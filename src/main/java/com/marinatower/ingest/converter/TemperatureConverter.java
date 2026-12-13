package com.marinatower.ingest.converter;

import com.marinatower.common.DateTimeUtil;
import com.marinatower.ingest.IngestConstants;
import com.marinatower.reading.ReadingConstants.Metrics;
import com.marinatower.reading.ReadingConstants.Units;
import com.marinatower.reading.context.ReadingContext;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

import java.util.List;

/**
 * Vendor A, temperature sensor (JSON).
 * {"devId": "TMP-101", "ts": 1765000000, "t": 29.4, "bat": 87}
 * ts = Unix time in seconds (UTC), t = temperature in °C, bat = battery %.
 */
@Component
public class TemperatureConverter implements DeviceConverter {

    private static final String DEVICE_ID = "devId";
    private static final String TIME = "ts";
    private static final String TEMPERATURE = "t";
    private static final String BATTERY = "bat";

    /** Above this, ts is almost certainly milliseconds sent by mistake (year 2286). */
    private static final long MAX_EPOCH_SECONDS = 10_000_000_000L;

    @Override
    public String getDeviceType() {
        return IngestConstants.DeviceType.TEMPERATURE;
    }

    @Override
    public List<ReadingContext> convert(String rawBody) {
        JsonNode json = IngestUtil.parseJsonBody(rawBody);

        String deviceId = IngestUtil.getMandatoryString(json, DEVICE_ID);
        IngestUtil.validateDeviceId(deviceId, DEVICE_ID);

        long epochSeconds = IngestUtil.getMandatoryLong(json, TIME);
        long ttime = convertToMillis(epochSeconds);

        double temperature = IngestUtil.getMandatoryDecimal(json, TEMPERATURE);
        IngestUtil.validateValueInRange(TEMPERATURE, temperature, -40, 85);

        double battery = IngestUtil.getMandatoryDecimal(json, BATTERY);
        IngestUtil.validateValueInRange(BATTERY, battery, 0, 100);

        return List.of(
                new ReadingContext(deviceId, ttime, Metrics.TEMPERATURE, temperature, Units.CELSIUS),
                new ReadingContext(deviceId, ttime, Metrics.BATTERY, battery, Units.PERCENT));
    }

    /** Device sends seconds; we store milliseconds. Rejects a value that is already in milliseconds. */
    private long convertToMillis(long epochSeconds) {
        if (epochSeconds >= MAX_EPOCH_SECONDS) {
            throw IngestUtil.createValidationException("Field 'ts' must be a Unix timestamp in seconds, got "
                    + epochSeconds + " (looks like milliseconds)");
        }
        if (epochSeconds <= 0) {
            throw IngestUtil.createValidationException("Field 'ts' must be a Unix timestamp in seconds, got " + epochSeconds);
        }
        return DateTimeUtil.convertSecondsToMillis(epochSeconds);
    }
}
