package com.throttlix.util;

import com.throttlix.dao.ApiKeyDAO.ApiKeySummary;
import com.throttlix.dao.RateLimitPolicyDAO.PolicyView;
import com.throttlix.dao.RequestLogDAO.AlgorithmStat;
import com.throttlix.dao.RequestLogDAO.ClientStat;
import com.throttlix.dao.RequestLogDAO.DashboardAnalytics;
import com.throttlix.dao.RequestLogDAO.EndpointStat;
import com.throttlix.dao.RequestLogDAO.TimeBucketStat;
import com.throttlix.model.Client;
import com.throttlix.model.RequestLog;
import com.throttlix.service.ApiKeyManagementService.GeneratedApiKey;
import com.throttlix.service.ApiKeyManagementService.RevokeResult;
import com.throttlix.service.RequestLogService.PagedLogsResult;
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
    private static final Pattern BOOLEAN_FIELD = Pattern.compile("\"([^\"]+)\"\\s*:\\s*(true|false)");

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

        Matcher boolMatcher = BOOLEAN_FIELD.matcher(trimmed);
        while (boolMatcher.find()) {
            fields.putIfAbsent(boolMatcher.group(1), boolMatcher.group(2));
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

    public static String policiesToJson(List<PolicyView> policies) {
        StringBuilder sb = new StringBuilder();
        sb.append("{\"status\":\"SUCCESS\",\"count\":").append(policies.size()).append(",\"policies\":[");
        for (int i = 0; i < policies.size(); i++) {
            if (i > 0) sb.append(',');
            appendPolicyObject(sb, policies.get(i));
        }
        sb.append("]}");
        return sb.toString();
    }

    public static String policyResponseToJson(String status, PolicyView policy) {
        StringBuilder sb = new StringBuilder();
        sb.append("{\"status\":\"").append(escapeJson(status)).append("\",\"policy\":");
        appendPolicyObject(sb, policy);
        sb.append('}');
        return sb.toString();
    }

    private static void appendPolicyObject(StringBuilder sb, PolicyView p) {
        sb.append('{')
                .append("\"policyId\":").append(p.policyId()).append(',')
                .append("\"name\":\"").append(escapeJson(p.name())).append("\",")
                .append("\"algorithm\":\"").append(p.algorithm().name()).append("\",")
                .append("\"requestLimit\":").append(p.requestLimit()).append(',')
                .append("\"windowSeconds\":").append(p.windowSeconds()).append(',')
                .append("\"refillTokens\":").append(p.refillTokens() != null ? p.refillTokens() : "null").append(',')
                .append("\"refillDurationMillis\":").append(p.refillDurationMillis() != null ? p.refillDurationMillis() : "null").append(',')
                .append("\"enabled\":").append(p.enabled()).append(',')
                .append("\"createdAt\":\"").append(p.createdAt().toString()).append("\",")
                .append("\"assignedClients\":[");
        List<String> clients = p.assignedClients();
        for (int i = 0; i < clients.size(); i++) {
            if (i > 0) sb.append(',');
            sb.append('"').append(escapeJson(clients.get(i))).append('"');
        }
        sb.append("]}");
    }

    public static String logsToJson(PagedLogsResult paged) {
        StringBuilder sb = new StringBuilder();
        sb.append("{\"status\":\"SUCCESS\"")
                .append(",\"totalCount\":").append(paged.totalCount())
                .append(",\"page\":").append(paged.page())
                .append(",\"pageSize\":").append(paged.pageSize())
                .append(",\"logs\":[");
        List<RequestLog> logs = paged.logs();
        for (int i = 0; i < logs.size(); i++) {
            if (i > 0) sb.append(',');
            RequestLog l = logs.get(i);
            sb.append('{')
                    .append("\"logId\":").append(l.logId()).append(',')
                    .append("\"requestId\":").append(l.requestId() != null ? "\"" + escapeJson(l.requestId()) + "\"" : "null").append(',')
                    .append("\"clientId\":").append(l.clientId() != null ? l.clientId() : "null").append(',')
                    .append("\"clientName\":").append(l.clientName() != null ? "\"" + escapeJson(l.clientName()) + "\"" : "null").append(',')
                    .append("\"apiKeyId\":").append(l.apiKeyId() != null ? l.apiKeyId() : "null").append(',')
                    .append("\"apiKeyName\":").append(l.apiKeyName() != null ? "\"" + escapeJson(l.apiKeyName()) + "\"" : "null").append(',')
                    .append("\"endpoint\":\"").append(escapeJson(l.endpoint())).append("\",")
                    .append("\"httpMethod\":\"").append(escapeJson(l.httpMethod())).append("\",")
                    .append("\"statusCode\":").append(l.statusCode()).append(',')
                    .append("\"algorithm\":").append(l.algorithm() != null ? "\"" + escapeJson(l.algorithm()) + "\"" : "null").append(',')
                    .append("\"allowed\":").append(l.allowed()).append(',')
                    .append("\"latencyMs\":").append(l.latencyMs()).append(',')
                    .append("\"requestedAt\":\"").append(l.requestedAt().toString()).append('"')
                    .append('}');
        }
        sb.append("]}");
        return sb.toString();
    }

    public static String analyticsToJson(DashboardAnalytics a) {
        StringBuilder sb = new StringBuilder();
        sb.append("{\"status\":\"SUCCESS\"")
                .append(",\"totalRequests\":").append(a.totalRequests())
                .append(",\"successfulRequests\":").append(a.successfulRequests())
                .append(",\"blockedRequests\":").append(a.blockedRequests())
                .append(",\"activeApiKeys\":").append(a.activeApiKeys())
                .append(",\"algorithmStats\":[");
        for (int i = 0; i < a.algorithmStats().size(); i++) {
            if (i > 0) sb.append(',');
            AlgorithmStat s = a.algorithmStats().get(i);
            sb.append("{\"algorithm\":\"").append(escapeJson(s.algorithm()))
                    .append("\",\"total\":").append(s.total())
                    .append(",\"allowed\":").append(s.allowed())
                    .append(",\"rejected\":").append(s.rejected()).append('}');
        }
        sb.append("],\"topEndpoints\":[");
        for (int i = 0; i < a.topEndpoints().size(); i++) {
            if (i > 0) sb.append(',');
            EndpointStat e = a.topEndpoints().get(i);
            sb.append("{\"endpoint\":\"").append(escapeJson(e.endpoint()))
                    .append("\",\"total\":").append(e.total())
                    .append(",\"allowed\":").append(e.allowed())
                    .append(",\"rejected\":").append(e.rejected()).append('}');
        }
        sb.append("],\"clientUsage\":[");
        for (int i = 0; i < a.clientUsage().size(); i++) {
            if (i > 0) sb.append(',');
            ClientStat c = a.clientUsage().get(i);
            sb.append("{\"client\":\"").append(escapeJson(c.clientName()))
                    .append("\",\"total\":").append(c.total())
                    .append(",\"allowed\":").append(c.allowed())
                    .append(",\"rejected\":").append(c.rejected()).append('}');
        }
        sb.append("],\"volumeOverTime\":[");
        for (int i = 0; i < a.volumeOverTime().size(); i++) {
            if (i > 0) sb.append(',');
            TimeBucketStat t = a.volumeOverTime().get(i);
            sb.append("{\"time\":\"").append(escapeJson(t.time()))
                    .append("\",\"total\":").append(t.total())
                    .append(",\"allowed\":").append(t.allowed())
                    .append(",\"rejected\":").append(t.rejected())
                    .append(",\"avgLatency\":").append(t.avgLatencyMs()).append('}');
        }
        sb.append("]}");
        return sb.toString();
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
