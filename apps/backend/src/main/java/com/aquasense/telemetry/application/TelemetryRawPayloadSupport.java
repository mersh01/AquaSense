package com.aquasense.telemetry.application;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

@Component
public class TelemetryRawPayloadSupport {

    static final int MAX_RAW_PAYLOAD_BYTES = 16_384;

    private final ObjectMapper objectMapper;

    public TelemetryRawPayloadSupport(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public RawPayloadCapture capture(JsonNode rawPayload) {
        if (rawPayload == null || rawPayload.isNull()) {
            return RawPayloadCapture.empty();
        }
        String canonical = rawPayload.toString();
        byte[] bytes = canonical.getBytes(StandardCharsets.UTF_8);
        if (bytes.length > MAX_RAW_PAYLOAD_BYTES) {
            throw new InvalidTelemetryException(
                    "RAW_PAYLOAD_TOO_LARGE",
                    "rawPayload exceeds maximum size of " + MAX_RAW_PAYLOAD_BYTES + " bytes");
        }
        try {
            objectMapper.readTree(canonical);
        } catch (Exception ex) {
            throw new InvalidTelemetryException("RAW_PAYLOAD_INVALID", "rawPayload must be valid JSON");
        }
        return new RawPayloadCapture(canonical, sha256Hex(bytes));
    }

    public RawPayloadCapture captureFromJsonString(String json) {
        if (json == null || json.isBlank()) {
            return RawPayloadCapture.empty();
        }
        try {
            return capture(objectMapper.readTree(json));
        } catch (InvalidTelemetryException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new InvalidTelemetryException("RAW_PAYLOAD_INVALID", "rawPayload must be valid JSON");
        }
    }

    private static String sha256Hex(byte[] bytes) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(bytes));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 not available", ex);
        }
    }

    public record RawPayloadCapture(String json, String sha256) {
        static RawPayloadCapture empty() {
            return new RawPayloadCapture(null, null);
        }
    }
}