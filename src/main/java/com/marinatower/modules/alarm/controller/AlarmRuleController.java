package com.marinatower.modules.alarm.controller;

import com.marinatower.modules.alarm.context.AlarmRuleContext;
import com.marinatower.modules.alarm.dto.AlarmRuleRequest;
import com.marinatower.modules.alarm.service.AlarmRuleService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * CRUD for /rules (like a thin Struts action: it only calls the service).
 * A rule that has raised alarms cannot be deleted (409): disable it with PUT instead.
 */
@RestController
@RequestMapping("/rules")
public class AlarmRuleController {

    private final AlarmRuleService alarmRuleService;

    public AlarmRuleController(AlarmRuleService alarmRuleService) {
        this.alarmRuleService = alarmRuleService;
    }

    @GetMapping
    public List<AlarmRuleContext> getRules() {
        return alarmRuleService.getRules();
    }

    @GetMapping("/{id}")
    public AlarmRuleContext getRule(@PathVariable long id) {
        return alarmRuleService.getRule(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public AlarmRuleContext addRule(@RequestBody AlarmRuleRequest request) {
        return alarmRuleService.addRule(request);
    }

    @PutMapping("/{id}")
    public AlarmRuleContext updateRule(@PathVariable long id, @RequestBody AlarmRuleRequest request) {
        return alarmRuleService.updateRule(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteRule(@PathVariable long id) {
        alarmRuleService.deleteRule(id);
    }
}
