package com.marinatower.ingest.converter;

import com.marinatower.common.RESTException;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConverterRegistryTest {

    private final ConverterRegistry registry = new ConverterRegistry(List.of(
            new TemperatureConverter(), new LeakSensorConverter(), new FcuConverter()));

    @Test
    void findsConverterByType() {
        assertInstanceOf(FcuConverter.class, registry.getConverter("fcu"));
        assertInstanceOf(LeakSensorConverter.class, registry.getConverter("leak"));
        assertInstanceOf(TemperatureConverter.class, registry.getConverter("temperature"));
    }

    @Test
    void lookupIsCaseInsensitive() {
        assertInstanceOf(FcuConverter.class, registry.getConverter("FCU"));
        assertInstanceOf(TemperatureConverter.class, registry.getConverter(" Temperature "));
    }

    @Test
    void listsSupportedTypes() {
        assertEquals(Set.of("fcu", "leak", "temperature"), registry.getSupportedTypes());
    }

    @Test
    void rejectsUnknownType() {
        RESTException e = assertThrows(RESTException.class, () -> registry.getConverter("humidity"));
        assertTrue(e.getMessage().contains("Unknown device type 'humidity'"));
        assertTrue(e.getMessage().contains("[fcu, leak, temperature]"));
    }

    @Test
    void rejectsNullType() {
        assertThrows(RESTException.class, () -> registry.getConverter(null));
    }
}
