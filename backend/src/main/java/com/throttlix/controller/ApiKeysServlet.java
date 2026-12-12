package com.throttlix.controller;

import com.throttlix.service.ApiKeyManagementService;
import com.throttlix.service.ApiKeyManagementService.GeneratedApiKey;
import com.throttlix.service.ApiKeyManagementService.ResourceNotFoundException;
import com.throttlix.service.ApiKeyManagementService.RevokeResult;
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

@WebServlet("/api/keys/*")
public class ApiKeysServlet extends HttpServlet {

    private final ApiKeyManagementService managementService;

    public ApiKeysServlet() {
        this(new ApiKeyManagementService());
    }

    public ApiKeysServlet(ApiKeyManagementService managementService) {
        this.managementService = managementService;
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
            String json = ManagementJsonSupport.apiKeysToJson(managementService.listApiKeys());
            response.setStatus(HttpServletResponse.SC_OK);
            response.getWriter().write(json);
        } catch (SQLException e) {
            writeError(response, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, "ERROR", "Failed to retrieve API keys");
        }
    }

    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        configureJson(response);
        String pathInfo = request.getPathInfo();
        if (pathInfo != null && !"/".equals(pathInfo)) {
            writeError(response, HttpServletResponse.SC_NOT_FOUND, "NOT_FOUND", "Endpoint not found");
            return;
        }

        try {
            String body = readBody(request);
            Map<String, String> fields = ManagementJsonSupport.parseFlatJsonObject(body);
            Long clientId = parseOptionalLong(fields.get("clientId"));
            String clientName = fields.get("clientName");
            String name = fields.get("name");

            GeneratedApiKey created = managementService.generateApiKey(clientId, clientName, name);
            response.setStatus(HttpServletResponse.SC_CREATED);
            response.getWriter().write(ManagementJsonSupport.generatedKeyToJson(created));
        } catch (IllegalArgumentException e) {
            writeError(response, HttpServletResponse.SC_BAD_REQUEST, "BAD_REQUEST", e.getMessage());
        } catch (ResourceNotFoundException e) {
            writeError(response, HttpServletResponse.SC_NOT_FOUND, "NOT_FOUND", e.getMessage());
        } catch (SQLException e) {
            writeError(response, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, "ERROR", "Failed to generate API key");
        }
    }

    @Override
    protected void doDelete(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        configureJson(response);
        String pathInfo = request.getPathInfo();
        if (pathInfo == null || pathInfo.length() <= 1) {
            writeError(response, HttpServletResponse.SC_BAD_REQUEST, "BAD_REQUEST", "API key ID is required in path /api/keys/{id}");
            return;
        }

        String idPart = pathInfo.substring(1);
        long apiKeyId;
        try {
            apiKeyId = Long.parseLong(idPart);
        } catch (NumberFormatException e) {
            writeError(response, HttpServletResponse.SC_BAD_REQUEST, "BAD_REQUEST", "Invalid API key ID: must be a positive integer");
            return;
        }

        try {
            RevokeResult result = managementService.revokeApiKey(apiKeyId);
            response.setStatus(HttpServletResponse.SC_OK);
            response.getWriter().write(ManagementJsonSupport.revokeResultToJson(result));
        } catch (IllegalArgumentException e) {
            writeError(response, HttpServletResponse.SC_BAD_REQUEST, "BAD_REQUEST", e.getMessage());
        } catch (ResourceNotFoundException e) {
            writeError(response, HttpServletResponse.SC_NOT_FOUND, "NOT_FOUND", e.getMessage());
        } catch (SQLException e) {
            writeError(response, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, "ERROR", "Failed to revoke API key");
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

    private static Long parseOptionalLong(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return Long.parseLong(value.trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("clientId must be a valid integer");
        }
    }
}
