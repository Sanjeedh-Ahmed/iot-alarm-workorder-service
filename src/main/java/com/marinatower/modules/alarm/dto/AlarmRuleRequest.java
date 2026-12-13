package com.marinatower.modules.alarm.dto;

import lombok.Getter;
import lombok.Setter;

/**
 * Input for POST /rules and PUT /rules/{id}.
 * Example: {"name":"High setpoint","metric":"setpoint","operator":">","threshold":30,
 *           "durationMinutes":0,"severity":"LOW","enabled":true}
 * durationMinutes defaults to 0 and enabled to true when left out.
 */
@Getter
@Setter
public class AlarmRuleRequest {

    private String name;
    private String metric;
    private String operator;
    private Double threshold;
    private Integer durationMinutes;
    private String severity;
    private Boolean enabled;
}
