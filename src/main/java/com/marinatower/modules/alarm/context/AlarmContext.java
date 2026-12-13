package com.marinatower.modules.alarm.context;

import lombok.Getter;
import lombok.Setter;

/**
 * One problem on one asset, from when it was raised until it cleared.
 * Times are epoch milliseconds in UTC, taken from the readings; clearedTime is -1 while ACTIVE.
 */
@Getter
@Setter
public class AlarmContext {

    private long id = -1;
    private long ruleId = -1;
    private String ruleName;
    private long assetId = -1;
    private String deviceId;
    private String severity;
    private String status;
    private String message;
    private long raisedTime = -1;
    private long clearedTime = -1;
}
