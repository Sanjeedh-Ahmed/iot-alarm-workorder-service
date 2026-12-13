package com.marinatower.ingest.converter;

import com.marinatower.reading.context.ReadingContext;

import java.util.List;

/**
 * Converts one vendor's raw message into standard readings.
 * To add a vendor: write one @Component class implementing this; ConverterRegistry finds it.
 */
public interface DeviceConverter {

    /** The device type in the URL, e.g. "temperature" for POST /ingest/temperature. */
    String getDeviceType();

    /** @throws com.marinatower.common.RESTException VALIDATION_ERROR if the message is invalid */
    List<ReadingContext> convert(String rawBody);
}
