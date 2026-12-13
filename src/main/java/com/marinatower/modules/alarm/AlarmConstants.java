package com.marinatower.modules.alarm;

import java.util.List;

/** Fixed values used by alarm rules and alarms. */
public class AlarmConstants {

    private AlarmConstants() {
    }

    /** Alarm status: ACTIVE while the problem is happening, CLEARED once readings are normal again. */
    public static class Status {
        public static final String ACTIVE = "ACTIVE";
        public static final String CLEARED = "CLEARED";

        public static final List<String> ALL = List.of(ACTIVE, CLEARED);
    }

    public static class Severity {
        public static final String CRITICAL = "CRITICAL";
        public static final String HIGH = "HIGH";
        public static final String MEDIUM = "MEDIUM";
        public static final String LOW = "LOW";

        public static final List<String> ALL = List.of(CRITICAL, HIGH, MEDIUM, LOW);
    }
}
