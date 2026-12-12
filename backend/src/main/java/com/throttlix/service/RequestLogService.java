package com.throttlix.service;

import com.throttlix.auth.ApiKeyAuthService;
import com.throttlix.dao.ApiKeyDAO;
import com.throttlix.dao.ClientDAO;
import com.throttlix.dao.RequestLogDAO;
import com.throttlix.dao.RequestLogDAO.DashboardAnalytics;
import com.throttlix.database.DatabaseConfig;
import com.throttlix.model.ApiKey;
import com.throttlix.model.Client;
import com.throttlix.model.RequestLog;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Service layer for persistent request logging and real database-backed analytics.
 * Logging failures are caught and logged safely so they never disrupt gateway auth or rate limiting.
 */
public class RequestLogService {

    private static final Logger LOGGER = Logger.getLogger(RequestLogService.class.getName());

    private final RequestLogDAO requestLogDAO;
    private final ApiKeyDAO apiKeyDAO;
    private final ClientDAO clientDAO;
    private final DatabaseConfig databaseConfig;

    public RequestLogService() {
        this(new RequestLogDAO(), new ApiKeyDAO(), new ClientDAO(), new DatabaseConfig());
    }

    public RequestLogService(
            RequestLogDAO requestLogDAO,
            ApiKeyDAO apiKeyDAO,
            ClientDAO clientDAO,
            DatabaseConfig databaseConfig) {
        this.requestLogDAO = requestLogDAO;
        this.apiKeyDAO = apiKeyDAO;
        this.clientDAO = clientDAO;
        this.databaseConfig = databaseConfig;
    }

    public void recordRequest(
            String requestId,
            String rawApiKey,
            String resolvedClientName,
            String endpoint,
            String httpMethod,
            int statusCode,
            String algorithm,
            boolean allowed,
            int latencyMs) {
        if (databaseConfig == null || requestLogDAO == null) {
            return;
        }

        try (Connection connection = databaseConfig.getConnection()) {
            Long clientId = null;
            Long apiKeyId = null;

            if (rawApiKey != null && !rawApiKey.isBlank() && apiKeyDAO != null) {
                String keyHash = ApiKeyAuthService.hashKey(rawApiKey.trim());
                Optional<ApiKey> keyRecord = apiKeyDAO.findByKeyHash(connection, keyHash);
                if (keyRecord.isPresent()) {
                    apiKeyId = keyRecord.get().apiKeyId();
                    clientId = keyRecord.get().clientId();
                }
            }

            if (clientId == null && resolvedClientName != null && !resolvedClientName.isBlank() && clientDAO != null) {
                Optional<Client> clientRecord = clientDAO.findClientByName(connection, resolvedClientName.trim());
                if (clientRecord.isPresent()) {
                    clientId = clientRecord.get().clientId();
                }
            }

            requestLogDAO.insertLog(
                    connection,
                    requestId,
                    clientId,
                    apiKeyId,
                    endpoint,
                    httpMethod,
                    statusCode,
                    algorithm,
                    allowed,
                    latencyMs
            );
        } catch (Exception e) {
            LOGGER.log(Level.WARNING, () -> "Failed to persist request log: " + e.getMessage());
        }
    }

    public PagedLogsResult getLogs(String search, String statusFilter, String endpoint, String algorithm, int page, int pageSize)
            throws SQLException {
        int safePage = Math.max(1, page);
        int safePageSize = Math.min(100, Math.max(1, pageSize));
        int offset = (safePage - 1) * safePageSize;

        try (Connection connection = databaseConfig.getConnection()) {
            long totalCount = requestLogDAO.countLogs(connection, search, statusFilter, endpoint, algorithm);
            List<RequestLog> logs = requestLogDAO.findLogs(connection, search, statusFilter, endpoint, algorithm, safePageSize, offset);
            return new PagedLogsResult(logs, totalCount, safePage, safePageSize);
        }
    }

    public DashboardAnalytics getDashboardAnalytics() throws SQLException {
        try (Connection connection = databaseConfig.getConnection()) {
            return requestLogDAO.getDashboardAnalytics(connection);
        }
    }

    public record PagedLogsResult(List<RequestLog> logs, long totalCount, int page, int pageSize) {}
}
