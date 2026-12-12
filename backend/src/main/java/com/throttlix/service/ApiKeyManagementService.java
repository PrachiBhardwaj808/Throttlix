package com.throttlix.service;

import com.throttlix.auth.ApiKeyAuthService;
import com.throttlix.dao.ApiKeyDAO;
import com.throttlix.dao.ApiKeyDAO.ApiKeySummary;
import com.throttlix.dao.ClientDAO;
import com.throttlix.database.DatabaseConfig;
import com.throttlix.model.ApiKey;
import com.throttlix.model.Client;
import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Optional;

/**
 * Service layer for managing registered clients and API key lifecycle (list, generate, revoke)
 * backed by MySQL via {@link ClientDAO} and {@link ApiKeyDAO}.
 */
public class ApiKeyManagementService {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final ApiKeyDAO apiKeyDAO;
    private final ClientDAO clientDAO;
    private final DatabaseConfig databaseConfig;

    public ApiKeyManagementService() {
        this(new ApiKeyDAO(), new ClientDAO(), new DatabaseConfig());
    }

    public ApiKeyManagementService(ApiKeyDAO apiKeyDAO, ClientDAO clientDAO, DatabaseConfig databaseConfig) {
        this.apiKeyDAO = apiKeyDAO;
        this.clientDAO = clientDAO;
        this.databaseConfig = databaseConfig;
    }

    public List<Client> listClients() throws SQLException {
        try (Connection connection = databaseConfig.getConnection()) {
            return clientDAO.findAllClients(connection);
        }
    }

    public List<ApiKeySummary> listApiKeys() throws SQLException {
        try (Connection connection = databaseConfig.getConnection()) {
            return apiKeyDAO.findAllKeys(connection);
        }
    }

    public GeneratedApiKey generateApiKey(Long clientId, String clientName, String keyName) throws SQLException {
        if (keyName == null || keyName.isBlank()) {
            throw new IllegalArgumentException("Key name is required");
        }
        boolean hasClientId = clientId != null && clientId > 0;
        boolean hasClientName = clientName != null && !clientName.isBlank();
        if (!hasClientId && !hasClientName) {
            throw new IllegalArgumentException("Either clientId or clientName is required");
        }

        try (Connection connection = databaseConfig.getConnection()) {
            Optional<Client> clientOpt = hasClientId
                    ? clientDAO.findClientById(connection, clientId)
                    : clientDAO.findClientByName(connection, clientName.trim());

            Client client = clientOpt.orElseThrow(() -> new ResourceNotFoundException("Client not found"));
            if (!client.active()) {
                throw new IllegalArgumentException("Cannot issue API key for an inactive client");
            }

            String rawKey = generateUniqueRawKey();
            String keyHash = ApiKeyAuthService.hashKey(rawKey);
            String cleanKeyName = keyName.trim();
            long apiKeyId = apiKeyDAO.createApiKey(connection, client.clientId(), cleanKeyName, keyHash);

            return new GeneratedApiKey(
                    apiKeyId,
                    client.clientId(),
                    client.name(),
                    cleanKeyName,
                    rawKey,
                    true,
                    Instant.now()
            );
        }
    }

    public RevokeResult revokeApiKey(long apiKeyId) throws SQLException {
        if (apiKeyId <= 0) {
            throw new IllegalArgumentException("API key ID must be a positive integer");
        }

        try (Connection connection = databaseConfig.getConnection()) {
            Optional<ApiKey> existing = apiKeyDAO.findById(connection, apiKeyId);
            if (existing.isEmpty()) {
                throw new ResourceNotFoundException("API key not found: " + apiKeyId);
            }
            if (!existing.get().active()) {
                return new RevokeResult(apiKeyId, false, "API key is already revoked");
            }

            boolean revoked = apiKeyDAO.revokeApiKeyById(connection, apiKeyId);
            return new RevokeResult(apiKeyId, revoked, revoked ? "API key revoked successfully" : "API key is already revoked");
        }
    }

    private static String generateUniqueRawKey() {
        byte[] randomBytes = new byte[24];
        SECURE_RANDOM.nextBytes(randomBytes);
        return "thx_live_" + Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes);
    }

    public record GeneratedApiKey(
            long apiKeyId,
            long clientId,
            String clientName,
            String name,
            String rawKey,
            boolean active,
            Instant createdAt
    ) {}

    public record RevokeResult(
            long apiKeyId,
            boolean revoked,
            String message
    ) {}

    public static class ResourceNotFoundException extends RuntimeException {
        public ResourceNotFoundException(String message) {
            super(message);
        }
    }
}
