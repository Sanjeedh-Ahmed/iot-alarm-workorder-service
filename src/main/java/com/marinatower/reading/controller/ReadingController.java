package com.marinatower.reading.controller;

import com.marinatower.reading.context.ReadingContext;
import com.marinatower.reading.service.ReadingService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Read readings back. Readings are only created by devices (POST /ingest/{deviceType})
 * and never edited: they are measurements.
 */
@RestController
public class ReadingController {

    private final ReadingService readingService;

    public ReadingController(ReadingService readingService) {
        this.readingService = readingService;
    }

    /** GET /assets/1/readings?from=1796710000000&to=1796720000000 (UTC millis, both optional), newest first. */
    @GetMapping("/assets/{id}/readings")
    public List<ReadingContext> getReadings(@PathVariable long id,
                                            @RequestParam(required = false) Long from,
                                            @RequestParam(required = false) Long to) {
        return readingService.getReadings(id, from, to);
    }

    /** GET /assets/1/latest: the latest value of each metric. */
    @GetMapping("/assets/{id}/latest")
    public List<ReadingContext> getLatestReadings(@PathVariable long id) {
        return readingService.getLatestReadings(id);
    }
}
