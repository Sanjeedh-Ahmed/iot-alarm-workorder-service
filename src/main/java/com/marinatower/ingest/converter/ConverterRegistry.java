package com.marinatower.ingest.converter;

import com.marinatower.common.ErrorCode;
import com.marinatower.common.RESTException;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Finds the converter for a device type: "fcu" -> FcuConverter.
 * Spring passes in every @Component that implements DeviceConverter.
 */
@Component
public class ConverterRegistry {

    /** TreeMap keeps the "Supported: [...]" list sorted. */
    private final Map<String, DeviceConverter> convertersByType = new TreeMap<>();

    public ConverterRegistry(List<DeviceConverter> converters) {
        for (DeviceConverter converter : converters) {
            String deviceType = converter.getDeviceType().trim().toLowerCase();
            if (convertersByType.containsKey(deviceType)) {
                // Fails at startup: two converters for one type is a coding error
                throw new IllegalStateException("Two converters registered for device type '" + deviceType + "': "
                        + convertersByType.get(deviceType).getClass().getSimpleName() + " and " + converter.getClass().getSimpleName());
            }
            convertersByType.put(deviceType, converter);
        }
    }

    /** @throws RESTException VALIDATION_ERROR if no converter handles this device type */
    public DeviceConverter getConverter(String deviceType) {
        DeviceConverter converter = null;
        if (StringUtils.isNotBlank(deviceType)) {
            converter = convertersByType.get(deviceType.trim().toLowerCase());
        }
        if (converter == null) {
            throw new RESTException(ErrorCode.VALIDATION_ERROR,
                    "Unknown device type '" + deviceType + "'. Supported: " + convertersByType.keySet());
        }
        return converter;
    }

    public Set<String> getSupportedTypes() {
        return convertersByType.keySet();
    }
}
