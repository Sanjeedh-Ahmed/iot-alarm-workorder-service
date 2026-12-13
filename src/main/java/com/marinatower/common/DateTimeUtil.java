package com.marinatower.common;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;

/**
 * Time conversions. All times in this service are epoch milliseconds in UTC (long),
 * the same way bmsconsole stores times (see RefCompUtil.convertDateToUtc).
 */
public class DateTimeUtil {

    private DateTimeUtil() {
    }

    public static long getCurrentTime() {
        return System.currentTimeMillis();
    }

    /** Local time without zone, in the given zone, to UTC millis. 2026-12-08 10:15 at +04:00 -> 06:15Z. */
    public static long convertToUtcMillis(LocalDateTime localDateTime, ZoneId zoneId) {
        return localDateTime.atZone(zoneId).toInstant().toEpochMilli();
    }

    /** Time with its own offset (e.g. 2026-12-08T10:15:00+04:00) to UTC millis. */
    public static long convertToUtcMillis(OffsetDateTime offsetDateTime) {
        return offsetDateTime.toInstant().toEpochMilli();
    }

    public static long convertSecondsToMillis(long epochSeconds) {
        return epochSeconds * 1000;
    }

    /** UTC millis to readable text, for logs and messages: 2026-12-08T06:15:00Z. */
    public static String getFormattedUtcTime(long utcMillis) {
        return Instant.ofEpochMilli(utcMillis).atZone(ZoneOffset.UTC).toInstant().toString();
    }
}
