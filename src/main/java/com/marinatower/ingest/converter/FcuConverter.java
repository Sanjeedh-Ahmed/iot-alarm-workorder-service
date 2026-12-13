package com.marinatower.ingest.converter;

import com.marinatower.common.DateTimeUtil;
import com.marinatower.ingest.IngestConstants;
import com.marinatower.reading.ReadingConstants.Metrics;
import com.marinatower.reading.ReadingConstants.Units;
import com.marinatower.reading.context.ReadingContext;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.List;

/**
 * Vendor C, FCU (fan coil unit) controller (hex payload inside JSON).
 * {"serial": "FCU-301", "time": "2026-12-08 10:15:00", "data": "01001A"}
 * time = Gulf time (UTC+4) without zone.
 * data = 3 hex bytes: fan state (00 off, 01 on), fault code (00 = none), setpoint °C (1A = 26).
 */
@Component
public class FcuConverter implements DeviceConverter {

    private static final String DEVICE_ID = "serial";
    private static final String TIME = "time";
    private static final String DATA = "data";

    /** Gulf Standard Time has no daylight saving, so a fixed +04:00 is exact. */
    public static final ZoneOffset GULF_STANDARD_TIME = ZoneOffset.ofHours(4);

    /** STRICT rejects impossible dates such as 2026-02-30. */
    private static final DateTimeFormatter TIME_FORMAT =
            DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss").withResolverStyle(ResolverStyle.STRICT);

    private static final String DATA_PATTERN = "[0-9A-Fa-f]{6}";

    @Override
    public String getDeviceType() {
        return IngestConstants.DeviceType.FCU;
    }

    @Override
    public List<ReadingContext> convert(String rawBody) {
        JsonNode json = IngestUtil.parseJsonBody(rawBody);

        String deviceId = IngestUtil.getMandatoryString(json, DEVICE_ID);
        IngestUtil.validateDeviceId(deviceId, DEVICE_ID);

        String gulfTime = IngestUtil.getMandatoryString(json, TIME);
        long ttime = convertGulfTimeToUtcMillis(gulfTime);

        String data = IngestUtil.getMandatoryString(json, DATA);

        if (!data.matches(DATA_PATTERN)) {
            throw IngestUtil.createValidationException("Field 'data' must be exactly 3 bytes of hex (6 characters 0-9/A-F), got '" + data + "'");
        }
        int fanState = getHexByte(data, 0);
        int faultCode = getHexByte(data, 1);
        int setpoint = getHexByte(data, 2);

        if (fanState > 1) {
            throw IngestUtil.createValidationException("Invalid fan state byte '" + data.substring(0, 2) + "': expected 00 (off) or 01 (on)");
        }

        return List.of(
                new ReadingContext(deviceId, ttime, Metrics.FAN_STATE, fanState, null),
                new ReadingContext(deviceId, ttime, Metrics.FAULT_CODE, faultCode, null),
                new ReadingContext(deviceId, ttime, Metrics.SETPOINT, setpoint, Units.CELSIUS));
    }

    /** "2026-12-08 10:15:00" Gulf time -> UTC millis of 2026-12-08 06:15:00. */
    private long convertGulfTimeToUtcMillis(String value) {
        try {
            LocalDateTime gulfTime = LocalDateTime.parse(value, TIME_FORMAT);
            return DateTimeUtil.convertToUtcMillis(gulfTime, GULF_STANDARD_TIME);
        } catch (DateTimeParseException e) {
            throw IngestUtil.createValidationException("Invalid time '" + value + "': expected yyyy-MM-dd HH:mm:ss, e.g. 2026-12-08 10:15:00");
        }
    }

    /** Byte number index (0-based) of a hex string, as 0..255. */
    private int getHexByte(String hex, int index) {
        int start = index * 2;                            // where the byte starts
        String twoChars = hex.substring(start, start + 2); // cut out 2 characters
        return Integer.parseInt(twoChars, 16);            // read them as hex (base 16)
    }
}
