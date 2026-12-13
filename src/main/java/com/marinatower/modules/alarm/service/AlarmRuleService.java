package com.marinatower.modules.alarm.service;

import com.marinatower.common.DateTimeUtil;
import com.marinatower.common.ErrorCode;
import com.marinatower.common.RESTException;
import com.marinatower.modules.alarm.AlarmConstants;
import com.marinatower.modules.alarm.NumberOperator;
import com.marinatower.modules.alarm.context.AlarmContext;
import com.marinatower.modules.alarm.context.AlarmRuleContext;
import com.marinatower.modules.alarm.dto.AlarmRuleRequest;
import com.marinatower.modules.alarm.repo.AlarmRepository;
import com.marinatower.modules.alarm.repo.AlarmRuleRepository;
import com.marinatower.modules.workorder.service.WorkOrderService;
import com.marinatower.reading.ReadingConstants;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/** Add, list and change alarm rules. A change applies from the next reading on. */
@Service
public class AlarmRuleService {

    private static final Logger LOGGER = LoggerFactory.getLogger(AlarmRuleService.class);

    private static final int MAX_NAME_LENGTH = 100;
    private static final int MAX_DURATION_MINUTES = 1440;   // one day

    private final AlarmRuleRepository alarmRuleRepository;
    private final AlarmRepository alarmRepository;
    private final WorkOrderService workOrderService;

    public AlarmRuleService(AlarmRuleRepository alarmRuleRepository, AlarmRepository alarmRepository,
                            WorkOrderService workOrderService) {
        this.alarmRuleRepository = alarmRuleRepository;
        this.alarmRepository = alarmRepository;
        this.workOrderService = workOrderService;
    }

    public List<AlarmRuleContext> getRules() {
        return alarmRuleRepository.findAllByOrderByIdAsc();
    }

    /** @throws RESTException RESOURCE_NOT_FOUND if there is no rule with this id */
    public AlarmRuleContext getRule(long id) {
        AlarmRuleContext rule = alarmRuleRepository.findById(id).orElse(null);
        if (rule == null) {
            throw new RESTException(ErrorCode.RESOURCE_NOT_FOUND, "Rule " + id + " not found");
        }
        return rule;
    }

    /** @throws RESTException VALIDATION_ERROR for bad input, CONFLICT if the name is already used */
    @Transactional
    public AlarmRuleContext addRule(AlarmRuleRequest request) {
        AlarmRuleContext rule = getValidatedRule(request);
        if (alarmRuleRepository.existsByName(rule.getName())) {
            throw new RESTException(ErrorCode.CONFLICT, "A rule named '" + rule.getName() + "' already exists");
        }

        alarmRuleRepository.saveAndFlush(rule);
        LOGGER.info("Rule {} added: {} ({} {} {}, {} min, {})", rule.getId(), rule.getName(), rule.getMetric(),
                rule.getOperator(), rule.getThreshold(), rule.getDurationMinutes(), rule.getSeverity());
        return rule;
    }

    /**
     * Replaces every field of the rule. Disabling a rule clears its ACTIVE alarms.
     *
     * @throws RESTException RESOURCE_NOT_FOUND, VALIDATION_ERROR or CONFLICT (name already used)
     */
    @Transactional
    public AlarmRuleContext updateRule(long id, AlarmRuleRequest request) {
        AlarmRuleContext rule = getRule(id);
        boolean wasEnabled = rule.isEnabled();   // remember before the new values are copied in

        // Validate and check the name first, then copy the new values onto the saved rule.
        AlarmRuleContext changes = getValidatedRule(request);
        if (alarmRuleRepository.existsByNameAndIdNot(changes.getName(), id)) {
            throw new RESTException(ErrorCode.CONFLICT, "A rule named '" + changes.getName() + "' already exists");
        }

        rule.setName(changes.getName());
        rule.setMetric(changes.getMetric());
        rule.setOperator(changes.getOperator());
        rule.setThreshold(changes.getThreshold());
        rule.setDurationMinutes(changes.getDurationMinutes());
        rule.setSeverity(changes.getSeverity());
        rule.setEnabled(changes.isEnabled());
        alarmRuleRepository.saveAndFlush(rule);

        if (wasEnabled && !rule.isEnabled()) {
            clearActiveAlarmsOfRule(rule);
        }
        LOGGER.info("Rule updated: {} ({} {} {}, {} min, {}, enabled={})", rule.getName(), rule.getMetric(),
                rule.getOperator(), rule.getThreshold(), rule.getDurationMinutes(), rule.getSeverity(), rule.isEnabled());
        return rule;
    }

    /** Refused (409) once the rule has raised alarms: disable it instead, so the alarm history keeps its rule. */
    @Transactional
    public void deleteRule(long id) {
        AlarmRuleContext rule = getRule(id);
        try {
            alarmRuleRepository.deleteNow(id);
        } catch (DataIntegrityViolationException e) {
            throw new RESTException(ErrorCode.CONFLICT, "Rule " + id + " (" + rule.getName()
                    + ") has alarms; disable it instead (PUT with \"enabled\": false)");
        }
        LOGGER.info("Rule {} deleted: {}", id, rule.getName());
    }

    /** A disabled rule cannot clear its own alarms any more, so clear them now and note it on their work orders. */
    private void clearActiveAlarmsOfRule(AlarmRuleContext rule) {
        List<AlarmContext> activeAlarms = alarmRepository.getActiveAlarmsOfRule(rule.getId());
        long now = DateTimeUtil.getCurrentTime();
        for (AlarmContext alarm : activeAlarms) {
            alarmRepository.clearAlarm(alarm.getId(), now);
            workOrderService.addAlarmClearedNote(alarm.getId(), "rule '" + rule.getName() + "' was disabled");
        }
        LOGGER.info("Rule {} disabled: cleared {} active alarm(s)", rule.getId(), activeAlarms.size());
    }

    /** Checks the request and turns it into a rule. Throws VALIDATION_ERROR on the first problem. */
    private AlarmRuleContext getValidatedRule(AlarmRuleRequest request) {
        if (StringUtils.isBlank(request.getName())) {
            throw new RESTException(ErrorCode.VALIDATION_ERROR, "name is required");
        }
        if (request.getName().trim().length() > MAX_NAME_LENGTH) {
            throw new RESTException(ErrorCode.VALIDATION_ERROR, "name must be at most " + MAX_NAME_LENGTH + " characters");
        }
        if (StringUtils.isBlank(request.getMetric())) {
            throw new RESTException(ErrorCode.VALIDATION_ERROR, "metric is required");
        }
        if (!ReadingConstants.Metrics.ALL.contains(request.getMetric())) {
            throw new RESTException(ErrorCode.VALIDATION_ERROR, "Unknown metric '" + request.getMetric()
                    + "' (allowed: " + String.join(", ", ReadingConstants.Metrics.ALL) + ")");
        }
        if (StringUtils.isBlank(request.getOperator())) {
            throw new RESTException(ErrorCode.VALIDATION_ERROR, "operator is required");
        }
        if (NumberOperator.getOperator(request.getOperator().trim()) == null) {
            throw new RESTException(ErrorCode.VALIDATION_ERROR, "Unknown operator '" + request.getOperator()
                    + "' (allowed: " + NumberOperator.getAllSymbols() + ")");
        }
        if (request.getThreshold() == null) {
            throw new RESTException(ErrorCode.VALIDATION_ERROR, "threshold is required");
        }
        if (request.getThreshold().isNaN() || request.getThreshold().isInfinite()) {
            throw new RESTException(ErrorCode.VALIDATION_ERROR, "threshold must be a number");
        }
        int durationMinutes = 0;
        if (request.getDurationMinutes() != null) {
            durationMinutes = request.getDurationMinutes();
        }
        if (durationMinutes < 0 || durationMinutes > MAX_DURATION_MINUTES) {
            throw new RESTException(ErrorCode.VALIDATION_ERROR,
                    "durationMinutes must be between 0 and " + MAX_DURATION_MINUTES);
        }
        if (StringUtils.isBlank(request.getSeverity())) {
            throw new RESTException(ErrorCode.VALIDATION_ERROR, "severity is required");
        }
        String severity = request.getSeverity().trim().toUpperCase();
        if (!AlarmConstants.Severity.ALL.contains(severity)) {
            throw new RESTException(ErrorCode.VALIDATION_ERROR, "Unknown severity '" + request.getSeverity()
                    + "' (allowed: " + String.join(", ", AlarmConstants.Severity.ALL) + ")");
        }

        AlarmRuleContext rule = new AlarmRuleContext();
        rule.setName(request.getName().trim());
        rule.setMetric(request.getMetric());
        rule.setOperator(request.getOperator().trim());
        rule.setThreshold(request.getThreshold());
        rule.setDurationMinutes(durationMinutes);
        rule.setSeverity(severity);
        rule.setEnabled(request.getEnabled() == null || request.getEnabled());
        return rule;
    }
}
