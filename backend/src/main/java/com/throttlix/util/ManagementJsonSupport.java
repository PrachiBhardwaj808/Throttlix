package com.throttlix.util;

import com.throttlix.dao.ApiKeyDAO.ApiKeySummary;
import com.throttlix.model.Client;
import com.throttlix.service.ApiKeyManagementService.GeneratedApiKey;
import com.throttlix.service.ApiKeyManagementService.RevokeResult;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Dependency-free JSON serialization and request-body parsing helpers for management endpoints.
 */
public final class ManagementJsonSupport {

    private static final Pattern STRING_FIELD = Pattern.compile("\"([^\"]+)\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"");
    private static final Pattern NUMBER_FIELD = Pattern.compile("\"([^\"]+)\"\\s*:\\s*(-?\\d+)");

    private ManagementJsonSupport() {
    }

    public static Map<String, String> parseFlatJsonObject(String json) {
        if (json == null || json.isBlank()) {
            throw new IllegalArgumentException("Request body must be a JSON object");
        }
        String trimmed = json.trim();
        if (!trimmed.startsWith("{") || !trimmed.endsWith("}")) {
            throw new IllegalArgumentException("Request body must be a valid JSON object");
        }

        Map<String, String> fields = new HashMap<>();
        Matcher stringMatcher = STRING_FIELD.matcher(trimmed);
        while (stringMatcher.find()) {
            fields.put(stringMatcher.group(1), unescapeJson(stringMatcher.group(2)));
        }

        Matcher numberMatcher = NUMBER_FIELD.matcher(trimmed);
        while (numberMatcher.find()) {
            fields.putIfAbsent(numberMatcher.group(1), numberMatcher.group(2));
        }

        return fields;
    }

    public static String clientsToJson(List<Client> clients) {
        StringBuilder sb = new StringBuilder();
        sb.append("{\"status\":\"SUCCESS\",\"count\":").append(clients.size()).append(",\"clients\":[");
        for (int i = 0; i < clients.size(); i++) {
            if (i > 0) sb.append(',');
            Client c = clients.get(i);
            sb.append('{')
                    .append("\"clientId\":").append(c.clientId()).append(',')
                    .append("\"name\":\"").append(escapeJson(c.name())).append("\",")
                    .append("\"active\":").append(c.active()).append(',')
                    .append("\"createdAt\":\"").append(c.createdAt().toString()).append('"')
                    .append('}');
        }
        sb.append("]}");
        return sb.toString();
    }

    public static String apiKeysToJson(List<ApiKeySummary> keys) {
        StringBuilder sb = new StringBuilder();
        sb.append("{\"status\":\"SUCCESS\",\"count\":").append(keys.size()).append(",\"keys\":[");
        for (int i = 0; i < keys.size(); i++) {
            if (i > 0) sb.append(',');
            ApiKeySummary k = keys.get(i);
            sb.append('{')
                    .append("\"apiKeyId\":").append(k.apiKeyId()).append(',')
                    .append("\"clientId\":").append(k.clientId()).append(',')
                    .append("\"clientName\":\"").append(escapeJson(k.clientName())).append("\",")
                    .append("\"name\":\"").append(escapeJson(k.name())).append("\",")
                    .append("\"active\":").append(k.active()).append(',')
                    .append("\"createdAt\":\"").append(k.createdAt().toString()).append("\",")
                    .append("\"revokedAt\":").append(k.revokedAt() != null ? "\"" + k.revokedAt().toString() + "\"" : "null")
                    .append('}');
        }
        sb.append("]}");
        return sb.toString();
    }

    public static String generatedKeyToJson(GeneratedApiKey created) {
        return "{"
                + "\"status\":\"CREATED\","
                + "\"apiKeyId\":" + created.apiKeyId() + ","
                + "\"clientId\":" + created.clientId() + ","
                + "\"clientName\":\"" + escapeJson(created.clientName()) + "\","
                + "\"name\":\"" + escapeJson(created.name()) + "\","
                + "\"rawKey\":\"" + escapeJson(created.rawKey()) + "\","
                + "\"active\":" + created.active() + ","
                + "\"createdAt\":\"" + created.createdAt().toString() + "\","
                + "\"message\":\"Store this rawKey securely; it will not be shown again.\""
                + "}";
    }

    public static String revokeResultToJson(RevokeResult result) {
        return "{"
                + "\"status\":\"SUCCESS\","
                + "\"apiKeyId\":" + result.apiKeyId() + ","
                + "\"revoked\":" + result.revoked() + ","
                + "\"message\":\"" + escapeJson(result.message()) + "\""
                + "}";
    }

    public static String errorToJson(String status, int statusCode, String message) {
        return "{\"status\":\"" + escapeJson(status) + "\",\"statusCode\":" + statusCode
                + ",\"message\":\"" + escapeJson(message) + "\"}";
    }

    public static String escapeJson(String value) {
        if (value == null) return "";
        StringBuilder sb = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\b' -> sb.append("\\b");
                case '\f' -> sb.append("\\f");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> {
                    if (c < 0x20) {
                        sb.append(String.format("\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
                }
            }
        }
        return sb.toString();
    }

    private static String unescapeJson(String value) {
        return value.replace("\\\"", "\"").replace("\\\\", "\\");
    }
}
