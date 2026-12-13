package com.marinatower.reading.context;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * One measured value from a device, in the standard format every vendor is converted to.
 * Example: FCU-301, ttime 1796710500000 (2026-12-08 06:15 UTC), setpoint, 26, °C
 * Times are epoch milliseconds in UTC.
 */
@Getter
@Setter
@NoArgsConstructor
public class ReadingContext {

    private long id = -1;
    private long assetId = -1;
    private String deviceId;
    private long ttime = -1;
    private String metric;
    private double value;
    private String unit;
    private long receivedTime = -1;

    public ReadingContext(String deviceId, long ttime, String metric, double value, String unit) {
        this.deviceId = deviceId;
        this.ttime = ttime;
        this.metric = metric;
        this.value = value;
        this.unit = unit;
    }
}
