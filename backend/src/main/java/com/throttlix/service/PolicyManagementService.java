package com.throttlix.service;

import com.throttlix.core.AlgorithmType;
import com.throttlix.core.RateLimitPolicy;
import com.throttlix.dao.ClientDAO;
import com.throttlix.dao.RateLimitPolicyDAO;
import com.throttlix.dao.RateLimitPolicyDAO.PolicyView;
import com.throttlix.database.DatabaseConfig;
import com.throttlix.model.Client;
import com.throttlix.service.ApiKeyManagementService.ResourceNotFoundException;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

/**
 * Service layer for rate-limit policy CRUD, client assignment, and cache eviction.
 */
public class PolicyManagementService {

    private final RateLimitPolicyDAO policyDAO;
    private final ClientDAO clientDAO;
    private final DatabaseConfig databaseConfig;
    private final RateLimiterService rateLimiterService;

    public PolicyManagementService(RateLimiterService rateLimiterService) {
        this(new RateLimitPolicyDAO(), new ClientDAO(), new DatabaseConfig(), rateLimiterService);
    }

    public PolicyManagementService(
            RateLimitPolicyDAO policyDAO,
            ClientDAO clientDAO,
            DatabaseConfig databaseConfig,
            RateLimiterService rateLimiterService) {
        this.policyDAO = policyDAO;
        this.clientDAO = clientDAO;
        this.databaseConfig = databaseConfig;
        this.rateLimiterService = rateLimiterService;
    }

    public List<PolicyView> listPolicies() throws SQLException {
        try (Connection connection = databaseConfig.getConnection()) {
            return policyDAO.findAllPolicies(connection);
        }
    }

    public PolicyView createPolicy(
            String name,
            AlgorithmType algorithm,
            int limit,
            Long windowSeconds,
            Integer refillTokens,
            Long refillDurationMillis,
            boolean enabled,
            Long assignClientId) throws SQLException {

        RateLimitPolicy domainPolicy = buildValidatedPolicy(
                "new", "template", algorithm, limit, windowSeconds, refillTokens, refillDurationMillis, enabled);
        String cleanName = requirePolicyName(name);

        try (Connection connection = databaseConfig.getConnection()) {
            connection.setAutoCommit(false);
            try {
                Client assignClient = null;
                if (assignClientId != null && assignClientId > 0) {
                    assignClient = clientDAO.findClientById(connection, assignClientId)
                            .orElseThrow(() -> new ResourceNotFoundException("Client not found: " + assignClientId));
                }

                long policyId = policyDAO.createPolicy(connection, cleanName, domainPolicy);
                if (assignClient != null) {
                    policyDAO.assignPolicyToClient(connection, assignClient.clientId(), policyId);
                }
                connection.commit();

                if (assignClient != null) {
                    evictClientCache(assignClient.name());
                }

                return findPolicyViewById(connection, policyId)
                        .orElseThrow(() -> new SQLException("Created policy could not be reloaded"));
            } catch (SQLException | RuntimeException e) {
                connection.rollback();
                throw e;
            } finally {
                connection.setAutoCommit(true);
            }
        }
    }

    public PolicyView updatePolicy(
            long policyId,
            String name,
            AlgorithmType algorithm,
            int limit,
            Long windowSeconds,
            Integer refillTokens,
            Long refillDurationMillis,
            boolean enabled,
            Long assignClientId) throws SQLException {

        if (policyId <= 0) {
            throw new IllegalArgumentException("Policy ID must be a positive integer");
        }
        String cleanName = requirePolicyName(name);
        RateLimitPolicy domainPolicy = buildValidatedPolicy(
                String.valueOf(policyId), "template", algorithm, limit, windowSeconds, refillTokens, refillDurationMillis, enabled);

        try (Connection connection = databaseConfig.getConnection()) {
            connection.setAutoCommit(false);
            try {
                Optional<RateLimitPolicy> existing = policyDAO.findPolicyById(connection, policyId, "template");
                if (existing.isEmpty()) {
                    throw new ResourceNotFoundException("Policy not found: " + policyId);
                }

                Client assignClient = null;
                if (assignClientId != null && assignClientId > 0) {
                    assignClient = clientDAO.findClientById(connection, assignClientId)
                            .orElseThrow(() -> new ResourceNotFoundException("Client not found: " + assignClientId));
                }

                List<String> affectedClients = policyDAO.findAssignedClientNames(connection, policyId);
                policyDAO.updatePolicyFull(connection, policyId, cleanName, domainPolicy);

                if (assignClient != null) {
                    policyDAO.assignPolicyToClient(connection, assignClient.clientId(), policyId);
                }
                connection.commit();

                if (assignClient != null) {
                    evictClientCache(assignClient.name());
                }
                for (String clientName : affectedClients) {
                    evictClientCache(clientName);
                }

                return findPolicyViewById(connection, policyId)
                        .orElseThrow(() -> new SQLException("Updated policy could not be reloaded"));
            } catch (SQLException | RuntimeException e) {
                connection.rollback();
                throw e;
            } finally {
                connection.setAutoCommit(true);
            }
        }
    }

    public PolicyView assignPolicy(long policyId, long clientId) throws SQLException {
        if (policyId <= 0 || clientId <= 0) {
            throw new IllegalArgumentException("Both policyId and clientId must be positive integers");
        }

        try (Connection connection = databaseConfig.getConnection()) {
            if (policyDAO.findPolicyById(connection, policyId, "template").isEmpty()) {
                throw new ResourceNotFoundException("Policy not found: " + policyId);
            }
            Client client = clientDAO.findClientById(connection, clientId)
                    .orElseThrow(() -> new ResourceNotFoundException("Client not found: " + clientId));

            policyDAO.assignPolicyToClient(connection, clientId, policyId);
            evictClientCache(client.name());

            return findPolicyViewById(connection, policyId)
                    .orElseThrow(() -> new SQLException("Assigned policy could not be reloaded"));
        }
    }

    public void deletePolicy(long policyId) throws SQLException {
        if (policyId <= 0) {
            throw new IllegalArgumentException("Policy ID must be a positive integer");
        }

        try (Connection connection = databaseConfig.getConnection()) {
            if (policyDAO.findPolicyById(connection, policyId, "template").isEmpty()) {
                throw new ResourceNotFoundException("Policy not found: " + policyId);
            }
            if (policyDAO.isPolicyAssigned(connection, policyId)) {
                throw new PolicyInUseException("Cannot delete policy " + policyId + " because it is assigned to one or more clients");
            }
            policyDAO.deletePolicyById(connection, policyId);
        }
    }

    private Optional<PolicyView> findPolicyViewById(Connection connection, long policyId) throws SQLException {
        return policyDAO.findAllPolicies(connection).stream()
                .filter(p -> p.policyId() == policyId)
                .findFirst();
    }

    private void evictClientCache(String clientName) {
        if (rateLimiterService != null && clientName != null) {
            rateLimiterService.evictClientPolicy(clientName);
        }
    }

    private static String requirePolicyName(String name) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Policy name is required");
        }
        return name.trim();
    }

    private static RateLimitPolicy buildValidatedPolicy(
            String policyId,
            String clientId,
            AlgorithmType algorithm,
            int limit,
            Long windowSeconds,
            Integer refillTokens,
            Long refillDurationMillis,
            boolean enabled) {
        if (algorithm == null) {
            throw new IllegalArgumentException("Algorithm type is required (TOKEN_BUCKET or SLIDING_WINDOW)");
        }
        if (limit <= 0) {
            throw new IllegalArgumentException("Request limit / capacity must be greater than 0");
        }

        if (algorithm == AlgorithmType.SLIDING_WINDOW) {
            long winSec = (windowSeconds != null) ? windowSeconds : 0L;
            if (winSec <= 0) {
                throw new IllegalArgumentException("windowSeconds must be greater than 0 for SLIDING_WINDOW");
            }
            return new RateLimitPolicy(policyId, clientId, algorithm, limit, winSec * 1000L, 0, 0L, enabled);
        }

        int rTokens = (refillTokens != null) ? refillTokens : 0;
        long rDuration = (refillDurationMillis != null) ? refillDurationMillis : 0L;
        if (rTokens <= 0) {
            throw new IllegalArgumentException("refillTokens must be greater than 0 for TOKEN_BUCKET");
        }
        if (rDuration <= 0) {
            throw new IllegalArgumentException("refillDurationMillis must be greater than 0 for TOKEN_BUCKET");
        }
        return new RateLimitPolicy(policyId, clientId, algorithm, limit, 0L, rTokens, rDuration, enabled);
    }

    public static class PolicyInUseException extends RuntimeException {
        public PolicyInUseException(String message) {
            super(message);
        }
    }
}
