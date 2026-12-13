package com.marinatower.modules.alarm.service;

import com.marinatower.common.DateTimeUtil;
import com.marinatower.common.ErrorCode;
import com.marinatower.common.RESTException;
import com.marinatower.modules.alarm.AlarmConstants;
import com.marinatower.modules.alarm.NumberOperator;
import com.marinatower.modules.alarm.context.AlarmContext;
import com.marinatower.modules.alarm.context.AlarmRuleContext;
import com.marinatower.modules.alarm.repo.AlarmRepository;
import com.marinatower.modules.alarm.repo.AlarmRuleRepository;
import com.marinatower.modules.workorder.service.WorkOrderService;
import com.marinatower.reading.context.ReadingContext;
import com.marinatower.reading.repo.ReadingRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * The rules engine: checks every saved reading against the rules for its metric,
 * then raises, keeps or clears the alarm.
 *
 * For each rule on the reading's metric:
 *   rule not broken -> clear the ACTIVE alarm, if there is one (auto-clear)
 *   rule broken     -> ACTIVE alarm already there: do nothing (no duplicates)
 *                      otherwise raise one (for a duration rule: only once it has held long enough)
 *
 * A new alarm creates its work order; a cleared alarm adds a note to that work order.
 */
@Service
public class AlarmService {

    private static final Logger LOGGER = LoggerFactory.getLogger(AlarmService.class);

    private static final long MILLIS_PER_MINUTE = 60 * 1000L;

    private final AlarmRuleRepository alarmRuleRepository;
    private final AlarmRepository alarmRepository;
    private final ReadingRepository readingRepository;
    private final WorkOrderService workOrderService;

    public AlarmService(AlarmRuleRepository alarmRuleRepository, AlarmRepository alarmRepository,
                        ReadingRepository readingRepository, WorkOrderService workOrderService) {
        this.alarmRuleRepository = alarmRuleRepository;
        this.alarmRepository = alarmRepository;
        this.readingRepository = readingRepository;
        this.workOrderService = workOrderService;
    }

    /**
     * Called right after readings are saved, in the same transaction.
     * Readings must already be saved, with assetId set.
     *
     * @return how many new alarms were raised
     */
    @Transactional
    public int processReadings(List<ReadingContext> readings) {
        int raisedCount = 0;
        for (ReadingContext reading : readings) {
            List<AlarmRuleContext> rules = alarmRuleRepository.findByMetricAndEnabledTrueOrderByIdAsc(reading.getMetric());
            if (rules.isEmpty()) {
                continue;
            }
            // The newest reading decides the alarm state. Normally that is the reading that just arrived.
            // If this one arrived late, a newer one is already stored, so the rules look at that one
            // instead: old data can never raise or clear an alarm. The late reading is still stored
            // and still counts in the 5-minute check.
            ReadingContext newestReading = readingRepository.getLatestReading(reading.getAssetId(), reading.getMetric());
            if (newestReading.getTtime() > reading.getTtime()) {
                LOGGER.info("Late reading {} {} at {}: rules checked on the newest reading at {}",
                        reading.getDeviceId(), reading.getMetric(), reading.getTtime(), newestReading.getTtime());
            }
            for (AlarmRuleContext rule : rules) {
                boolean raised = checkRule(rule, newestReading);
                if (raised) {
                    raisedCount++;
                }
            }
        }
        return raisedCount;
    }

    /** Newest first. status null = every alarm. */
    public List<AlarmContext> getAlarms(String status) {
        if (status == null) {
            return alarmRepository.getAlarms(null);
        }
        String upperCaseStatus = status.trim().toUpperCase();
        if (!AlarmConstants.Status.ALL.contains(upperCaseStatus)) {
            throw new RESTException(ErrorCode.VALIDATION_ERROR, "Unknown status '" + status
                    + "' (allowed: " + String.join(", ", AlarmConstants.Status.ALL) + ")");
        }
        return alarmRepository.getAlarms(upperCaseStatus);
    }

    /** @throws RESTException RESOURCE_NOT_FOUND if there is no alarm with this id */
    public AlarmContext getAlarm(long id) {
        AlarmContext alarm = alarmRepository.getAlarmById(id);
        if (alarm == null) {
            throw new RESTException(ErrorCode.RESOURCE_NOT_FOUND, "Alarm " + id + " not found");
        }
        return alarm;
    }

    /** @return true if a new alarm was raised */
    private boolean checkRule(AlarmRuleContext rule, ReadingContext reading) {
        NumberOperator operator = NumberOperator.getOperator(rule.getOperator());
        if (operator == null) {
            LOGGER.error("Rule {} has an unknown operator '{}': skipped", rule.getId(), rule.getOperator());
            return false;
        }
        boolean isRuleBroken = operator.evaluate(reading.getValue(), rule.getThreshold());
        AlarmContext activeAlarm = alarmRepository.getActiveAlarm(rule.getId(), reading.getAssetId());

        if (!isRuleBroken) {
            if (activeAlarm != null) {
                clearAlarm(activeAlarm, reading);
            }
            return false;
        }
        if (activeAlarm != null) {
            return false;   // still broken: keep the one ACTIVE alarm, no duplicate
        }
        if (rule.getDurationMinutes() > 0 && !isBrokenForDuration(rule, operator, reading)) {
            return false;   // broken, but not for long enough yet
        }
        return raiseAlarm(rule, operator, reading);
    }

    /**
     * For rules like "temperature above 28 for 5 minutes". Uses reading times (ttime),
     * not the time the messages arrived.
     */
    private boolean isBrokenForDuration(AlarmRuleContext rule, NumberOperator operator, ReadingContext reading) {
        Long breachStartTime = readingRepository.getBreachStartTime(reading.getAssetId(), reading.getMetric(),
                operator, rule.getThreshold(), reading.getTtime());
        if (breachStartTime == null) {
            return false;
        }
        long brokenForMillis = reading.getTtime() - breachStartTime;
        return brokenForMillis >= rule.getDurationMinutes() * MILLIS_PER_MINUTE;
    }

    private boolean raiseAlarm(AlarmRuleContext rule, NumberOperator operator, ReadingContext reading) {
        AlarmContext alarm = new AlarmContext();
        alarm.setRuleId(rule.getId());
        alarm.setAssetId(reading.getAssetId());
        alarm.setSeverity(rule.getSeverity());
        alarm.setMessage(getAlarmMessage(rule, operator, reading));
        alarm.setRaisedTime(reading.getTtime());

        long alarmId;
        try {
            alarmId = alarmRepository.addAlarm(alarm);
        } catch (DuplicateKeyException e) {
            // Another request raised the same alarm at the same moment (uk_alarm_one_active): keep that one.
            LOGGER.info("Alarm for rule {} on {} already raised by another request", rule.getId(), reading.getDeviceId());
            return false;
        }
        LOGGER.warn("Alarm {} raised [{}] {}", alarmId, rule.getSeverity(), alarm.getMessage());

        String title = rule.getName() + " - " + reading.getDeviceId();
        workOrderService.createWorkOrderForAlarm(alarmId, reading.getAssetId(), title, alarm.getMessage(),
                rule.getSeverity());
        return true;
    }

    private void clearAlarm(AlarmContext alarm, ReadingContext reading) {
        alarmRepository.clearAlarm(alarm.getId(), reading.getTtime());
        LOGGER.info("Alarm {} cleared: {} on {} is back to normal ({})", alarm.getId(), alarm.getRuleName(),
                reading.getDeviceId(), formatNumber(reading.getValue()));

        workOrderService.addAlarmClearedNote(alarm.getId(), reading.getMetric() + " back to normal ("
                + formatNumber(reading.getValue()) + ") at " + DateTimeUtil.getFormattedUtcTime(reading.getTtime()));
    }

    /** e.g. "High temperature on TMP-101: temperature 29.4 °C is above 28 °C for 5 min" */
    private String getAlarmMessage(AlarmRuleContext rule, NumberOperator operator, ReadingContext reading) {
        String unit = "";
        if (reading.getUnit() != null) {
            unit = " " + reading.getUnit();
        }
        String message = rule.getName() + " on " + reading.getDeviceId() + ": " + reading.getMetric() + " "
                + formatNumber(reading.getValue()) + unit + " is " + operator.getDescription() + " "
                + formatNumber(rule.getThreshold()) + unit;
        if (rule.getDurationMinutes() > 0) {
            message = message + " for " + rule.getDurationMinutes() + " min";
        }
        return message;
    }

    /** 28.0 -> "28", 29.4 -> "29.4" */
    private String formatNumber(double value) {
        if (value == Math.rint(value)) {
            return String.valueOf((long) value);
        }
        return String.valueOf(value);
    }
}
