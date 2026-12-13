package com.marinatower.modules.alarm.context;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/**
 * One alarm rule: raise an alarm when [metric] [operator] [threshold],
 * optionally only after it has held for durationMinutes.
 * Example: temperature > 28 for 5 minutes, severity MEDIUM.
 * Saved with JPA (AlarmRuleRepository); id is null until the rule is saved.
 */
@Getter
@Setter
@Entity
@Table(name = "alarm_rule")
public class AlarmRuleContext {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)   // MySQL AUTO_INCREMENT
    private Long id;

    private String name;
    private String metric;
    private String operator;
    private double threshold;

    @Column(name = "duration_minutes")
    private int durationMinutes;

    private String severity;
    private boolean enabled = true;
}
