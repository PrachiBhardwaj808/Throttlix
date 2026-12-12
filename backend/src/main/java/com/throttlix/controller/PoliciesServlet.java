package com.throttlix.controller;

import com.throttlix.core.AlgorithmType;
import com.throttlix.dao.RateLimitPolicyDAO.PolicyView;
import com.throttlix.service.ApiKeyManagementService.ResourceNotFoundException;
import com.throttlix.service.PolicyManagementService;
import com.throttlix.service.PolicyManagementService.PolicyInUseException;
import com.throttlix.service.RateLimiterService;
import com.throttlix.util.ManagementJsonSupport;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.BufferedReader;
import java.io.IOException;
import java.sql.SQLException;
import java.util.Map;

@WebServlet("/api/policies/*")
public class PoliciesServlet extends HttpServlet {

    private final PolicyManagementService policyService;

    public PoliciesServlet() {
        this(new PolicyManagementService(new RateLimiterService()));
    }

    public PoliciesServlet(PolicyManagementService policyService) {
        this.policyService = policyService;
    }

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        configureJson(response);
        String pathInfo = request.getPathInfo();
        if (pathInfo != null && !"/".equals(pathInfo)) {
            writeError(response, HttpServletResponse.SC_NOT_FOUND, "NOT_FOUND", "Endpoint not found");
            return;
        }

        try {
            response.setStatus(HttpServletResponse.SC_OK);
            response.getWriter().write(ManagementJsonSupport.policiesToJson(policyService.listPolicies()));
        } catch (SQLException e) {
            writeError(response, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, "ERROR", "Failed to retrieve policies");
        }
    }

    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        configureJson(response);
        String pathInfo = request.getPathInfo();

        try {
            String body = readBody(request);
            Map<String, String> fields = ManagementJsonSupport.parseFlatJsonObject(body);

            if (pathInfo != null && pathInfo.endsWith("/assign") && pathInfo.length() > "/assign".length() + 1) {
                long policyId = parsePositiveId(pathInfo.substring(1, pathInfo.length() - "/assign".length()));
                long clientId = parseRequiredLong(fields.get("clientId"), "clientId");
                PolicyView assigned = policyService.assignPolicy(policyId, clientId);
                response.setStatus(HttpServletResponse.SC_OK);
                response.getWriter().write(ManagementJsonSupport.policyResponseToJson("SUCCESS", assigned));
                return;
            }

            if (pathInfo != null && !"/".equals(pathInfo)) {
                writeError(response, HttpServletResponse.SC_NOT_FOUND, "NOT_FOUND", "Endpoint not found");
                return;
            }

            PolicyView created = policyService.createPolicy(
                    fields.get("name"),
                    parseAlgorithm(fields.get("algorithm")),
                    parseRequiredInt(fields.get("requestLimit"), "requestLimit"),
                    parseOptionalLong(fields.get("windowSeconds")),
                    parseOptionalInt(fields.get("refillTokens")),
                    parseOptionalLong(fields.get("refillDurationMillis")),
                    parseBooleanOrDefault(fields.get("enabled"), true),
                    parseOptionalLong(fields.get("assignClientId"))
            );
            response.setStatus(HttpServletResponse.SC_CREATED);
            response.getWriter().write(ManagementJsonSupport.policyResponseToJson("CREATED", created));
        } catch (IllegalArgumentException e) {
            writeError(response, HttpServletResponse.SC_BAD_REQUEST, "BAD_REQUEST", e.getMessage());
        } catch (ResourceNotFoundException e) {
            writeError(response, HttpServletResponse.SC_NOT_FOUND, "NOT_FOUND", e.getMessage());
        } catch (SQLException e) {
            writeError(response, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, "ERROR", "Failed to create policy");
        }
    }

    @Override
    protected void doPut(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        configureJson(response);
        String pathInfo = request.getPathInfo();
        if (pathInfo == null || pathInfo.length() <= 1) {
            writeError(response, HttpServletResponse.SC_BAD_REQUEST, "BAD_REQUEST", "Policy ID is required in path /api/policies/{id}");
            return;
        }

        try {
            long policyId = parsePositiveId(pathInfo.substring(1));
            String body = readBody(request);
            Map<String, String> fields = ManagementJsonSupport.parseFlatJsonObject(body);

            PolicyView updated = policyService.updatePolicy(
                    policyId,
                    fields.get("name"),
                    parseAlgorithm(fields.get("algorithm")),
                    parseRequiredInt(fields.get("requestLimit"), "requestLimit"),
                    parseOptionalLong(fields.get("windowSeconds")),
                    parseOptionalInt(fields.get("refillTokens")),
                    parseOptionalLong(fields.get("refillDurationMillis")),
                    parseBooleanOrDefault(fields.get("enabled"), true),
                    parseOptionalLong(fields.get("assignClientId"))
            );
            response.setStatus(HttpServletResponse.SC_OK);
            response.getWriter().write(ManagementJsonSupport.policyResponseToJson("SUCCESS", updated));
        } catch (IllegalArgumentException e) {
            writeError(response, HttpServletResponse.SC_BAD_REQUEST, "BAD_REQUEST", e.getMessage());
        } catch (ResourceNotFoundException e) {
            writeError(response, HttpServletResponse.SC_NOT_FOUND, "NOT_FOUND", e.getMessage());
        } catch (SQLException e) {
            writeError(response, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, "ERROR", "Failed to update policy");
        }
    }

    @Override
    protected void doDelete(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        configureJson(response);
        String pathInfo = request.getPathInfo();
        if (pathInfo == null || pathInfo.length() <= 1) {
            writeError(response, HttpServletResponse.SC_BAD_REQUEST, "BAD_REQUEST", "Policy ID is required in path /api/policies/{id}");
            return;
        }

        try {
            long policyId = parsePositiveId(pathInfo.substring(1));
            policyService.deletePolicy(policyId);
            response.setStatus(HttpServletResponse.SC_OK);
            response.getWriter().write("{\"status\":\"SUCCESS\",\"policyId\":" + policyId + ",\"deleted\":true}");
        } catch (IllegalArgumentException e) {
            writeError(response, HttpServletResponse.SC_BAD_REQUEST, "BAD_REQUEST", e.getMessage());
        } catch (ResourceNotFoundException e) {
            writeError(response, HttpServletResponse.SC_NOT_FOUND, "NOT_FOUND", e.getMessage());
        } catch (PolicyInUseException e) {
            writeError(response, HttpServletResponse.SC_CONFLICT, "CONFLICT", e.getMessage());
        } catch (SQLException e) {
            writeError(response, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, "ERROR", "Failed to delete policy");
        }
    }

    private static void configureJson(HttpServletResponse response) {
        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");
    }

    private static void writeError(HttpServletResponse response, int statusCode, String status, String message)
            throws IOException {
        response.setStatus(statusCode);
        response.getWriter().write(ManagementJsonSupport.errorToJson(status, statusCode, message));
    }

    private static String readBody(HttpServletRequest request) throws IOException {
        StringBuilder sb = new StringBuilder();
        try (BufferedReader reader = request.getReader()) {
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line);
            }
        }
        return sb.toString();
    }

    private static long parsePositiveId(String raw) {
        try {
            long id = Long.parseLong(raw.trim());
            if (id <= 0) throw new IllegalArgumentException("ID must be positive");
            return id;
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Invalid policy ID: must be a positive integer");
        }
    }

    private static AlgorithmType parseAlgorithm(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("algorithm is required");
        }
        try {
            return AlgorithmType.valueOf(raw.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Unsupported algorithm: " + raw);
        }
    }

    private static int parseRequiredInt(String raw, String field) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException(field + " is required");
        }
        try {
            return Integer.parseInt(raw.trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(field + " must be an integer");
        }
    }

    private static long parseRequiredLong(String raw, String field) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException(field + " is required");
        }
        try {
            return Long.parseLong(raw.trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(field + " must be an integer");
        }
    }

    private static Integer parseOptionalInt(String raw) {
        if (raw == null || raw.isBlank()) return null;
        try {
            return Integer.parseInt(raw.trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Expected an integer value");
        }
    }

    private static Long parseOptionalLong(String raw) {
        if (raw == null || raw.isBlank()) return null;
        try {
            return Long.parseLong(raw.trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Expected a numeric value");
        }
    }

    private static boolean parseBooleanOrDefault(String raw, boolean defaultVal) {
        if (raw == null || raw.isBlank()) return defaultVal;
        return Boolean.parseBoolean(raw.trim());
    }
}
