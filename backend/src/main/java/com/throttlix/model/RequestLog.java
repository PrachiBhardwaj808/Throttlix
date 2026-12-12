package com.throttlix.model;

import java.time.Instant;

/**
 * Domain record representing a persisted API gateway traffic log entry.
 * Never holds raw API keys or secrets.
 */
public record RequestLog(
        long logId,
        String requestId,
        Long clientId,
        String clientName,
        Long apiKeyId,
        String apiKeyName,
        String endpoint,
        String httpMethod,
        int statusCode,
        String algorithm,
        boolean allowed,
        int latencyMs,
        Instant requestedAt
) {}
