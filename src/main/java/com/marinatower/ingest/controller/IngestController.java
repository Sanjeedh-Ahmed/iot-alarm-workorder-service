package com.marinatower.ingest.controller;

import com.marinatower.ingest.converter.ConverterRegistry;
import com.marinatower.ingest.converter.DeviceConverter;
import com.marinatower.ingest.dto.IngestResponse;
import com.marinatower.reading.context.ReadingContext;
import com.marinatower.reading.service.ReadingService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.List;

/**
 * POST /ingest/{deviceType}: receives a raw device message and stores its readings.
 * Errors are thrown as RESTException and turned into JSON by RestExceptionHandler.
 */
@RestController
public class IngestController {

    private final ConverterRegistry converterRegistry;
    private final ReadingService readingService;

    public IngestController(ConverterRegistry converterRegistry, ReadingService readingService) {
        this.converterRegistry = converterRegistry;
        this.readingService = readingService;
    }

    @PostMapping("/ingest/{deviceType}")
    @ResponseStatus(HttpStatus.CREATED)
    public IngestResponse ingest(@PathVariable String deviceType, @RequestBody String body) {
        DeviceConverter converter = converterRegistry.getConverter(deviceType);
        List<ReadingContext> readings = converter.convert(body);
        int stored = readingService.addReadings(deviceType, readings);

        IngestResponse response = new IngestResponse();
        response.setDeviceType(converter.getDeviceType());
        response.setDeviceIds(getDeviceIds(readings));
        response.setStored(stored);
        return response;
    }

    private List<String> getDeviceIds(List<ReadingContext> readings) {
        List<String> deviceIds = new ArrayList<>();
        for (ReadingContext reading : readings) {
            if (!deviceIds.contains(reading.getDeviceId())) {
                deviceIds.add(reading.getDeviceId());
            }
        }
        return deviceIds;
    }
}
