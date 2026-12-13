package com.marinatower.ingest.converter;

import com.marinatower.common.ErrorCode;
import com.marinatower.common.RESTException;
import org.apache.commons.lang3.StringUtils;
import tools.jackson.core.JacksonException;
import tools.jackson.core.StreamReadFeature;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Parsing and validation helpers shared by the converters.
 * Every check throws RESTException(VALIDATION_ERROR) with a clear message.
 */
public class IngestUtil {

    private static final String DEVICE_ID_PATTERN = "[A-Za-z0-9_-]{1,64}";

    /** Strict JSON: rejects trailing text after the object and duplicate keys. */
    private static final JsonMapper JSON_MAPPER = JsonMapper.builder()
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION)
            .build();

    private IngestUtil() {
    }

    /** Returns the trimmed body. Throws 400 if it is null or blank. */
    public static String validateBodyNotEmpty(String rawBody) {
        if (StringUtils.isBlank(rawBody)) {
            throw createValidationException("Message body is empty");
        }
        return rawBody.trim();
    }

    /** Parses the body as one JSON object. Throws 400 for invalid JSON or a non-object (e.g. an array). */
    public static JsonNode parseJsonBody(String rawBody) {
        String body = validateBodyNotEmpty(rawBody);
        JsonNode json;
        try {
            json = JSON_MAPPER.readTree(body);
        } catch (JacksonException e) {
            throw createValidationException("Malformed JSON: " + e.getOriginalMessage());
        }
        if (json == null || !json.isObject()) {
            throw createValidationException("Expected a JSON object");
        }
        return json;
    }

    /** Reads a text field, e.g. "devId": "TMP-101". Throws 400 if missing, blank or not text. */
    public static String getMandatoryString(JsonNode json, String field) {
        JsonNode value = getMandatoryField(json, field);
        if (!value.isString() || value.asString().isBlank()) {
            throw createValidationException("Field '" + field + "' must be a non-empty string");
        }
        return value.asString().trim();
    }

    /** Reads a number field, e.g. "t": 29.4. Throws 400 if missing or not a number ("29.4" in quotes is rejected). */
    public static double getMandatoryDecimal(JsonNode json, String field) {
        JsonNode value = getMandatoryField(json, field);
        if (!value.isNumber() || !Double.isFinite(value.asDouble())) {
            throw createValidationException("Field '" + field + "' must be a number");
        }
        return value.asDouble();
    }

    /** Reads a whole-number field, e.g. "ts": 1796710500. Throws 400 if missing or has decimals. */
    public static long getMandatoryLong(JsonNode json, String field) {
        JsonNode value = getMandatoryField(json, field);
        if (!value.isIntegralNumber() || !value.canConvertToLong()) {
            throw createValidationException("Field '" + field + "' must be a whole number");
        }
        return value.asLong();
    }

    /** Throws 400 unless the id has only letters, digits, '-' and '_' (max 64). */
    public static void validateDeviceId(String deviceId, String field) {
        if (!deviceId.matches(DEVICE_ID_PATTERN)) {
            throw createValidationException("Field '" + field + "' is not a valid device id: '" + deviceId
                    + "' (allowed: letters, digits, '-', '_', max 64 characters)");
        }
    }

    /** Throws 400 if value is below min or above max. */
    public static void validateValueInRange(String field, double value, double min, double max) {
        if (value < min || value > max) {
            throw createValidationException("Field '" + field + "' out of range: " + value + " (expected " + min + " to " + max + ")");
        }
    }

    /** Builds the 400 exception; callers write: throw IngestUtil.createValidationException("..."). */
    public static RESTException createValidationException(String message) {
        return new RESTException(ErrorCode.VALIDATION_ERROR, message);
    }

    private static JsonNode getMandatoryField(JsonNode json, String field) {
        JsonNode value = json.get(field);
        if (value == null || value.isNull()) {
            throw createValidationException("Missing required field '" + field + "'");
        }
        return value;
    }
}
