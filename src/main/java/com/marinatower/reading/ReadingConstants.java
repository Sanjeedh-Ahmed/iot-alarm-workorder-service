package com.marinatower.reading;

import java.util.List;

/** Metric names and units stored in the reading table. */
public class ReadingConstants {

    private ReadingConstants() {
    }

    public static class Metrics {
        public static final String TEMPERATURE = "temperature";
        public static final String BATTERY = "battery";
        public static final String LEAK = "leak";
        public static final String BATTERY_VOLTAGE = "battery_voltage";
        public static final String FAN_STATE = "fan_state";
        public static final String FAULT_CODE = "fault_code";
        public static final String SETPOINT = "setpoint";

        /** Every metric a converter can produce; a rule must use one of these. */
        public static final List<String> ALL = List.of(TEMPERATURE, BATTERY, LEAK, BATTERY_VOLTAGE, FAN_STATE,
                FAULT_CODE, SETPOINT);
    }

    public static class Units {
        public static final String CELSIUS = "°C";
        public static final String PERCENT = "%";
        public static final String VOLT = "V";
    }
}
