package com.marinatower.modules.alarm.controller;

import com.marinatower.modules.alarm.context.AlarmContext;
import com.marinatower.modules.alarm.service.AlarmService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** /alarms: read alarms. They are raised and cleared only by the rules engine. */
@RestController
@RequestMapping("/alarms")
public class AlarmController {

    private final AlarmService alarmService;

    public AlarmController(AlarmService alarmService) {
        this.alarmService = alarmService;
    }

    /** GET /alarms, or GET /alarms?status=ACTIVE for what is wrong right now. Newest first. */
    @GetMapping
    public List<AlarmContext> getAlarms(@RequestParam(required = false) String status) {
        return alarmService.getAlarms(status);
    }

    @GetMapping("/{id}")
    public AlarmContext getAlarm(@PathVariable long id) {
        return alarmService.getAlarm(id);
    }
}
