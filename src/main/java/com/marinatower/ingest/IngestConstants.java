package com.marinatower.ingest;

/** Device types, as used in the URL: POST /ingest/{deviceType}. */
public class IngestConstants {

    private IngestConstants() {
    }

    public static class DeviceType {
        public static final String TEMPERATURE = "temperature";
        public static final String LEAK = "leak";
        public static final String FCU = "fcu";
    }
}
