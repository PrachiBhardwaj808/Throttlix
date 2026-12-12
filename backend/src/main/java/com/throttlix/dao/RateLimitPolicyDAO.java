package com.throttlix.dao;

import com.throttlix.core.AlgorithmType;
import com.throttlix.core.RateLimitPolicy;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public class RateLimitPolicyDAO {

    // Query 1: Find the active policy for a client by joining clients, client_policies, and rate_limit_policies
    private static final String FIND_ACTIVE_POLICY_SQL = """
            SELECT p.policy_id,
                   c.name AS client_name,
                   p.algorithm,
                   p.request_limit,
                   p.window_seconds,
                   p.refill_tokens,
                   p.refill_duration_millis,
                   p.enabled
            FROM clients c
            JOIN client_policies cp ON cp.client_id = c.client_id
            JOIN rate_limit_policies p ON p.policy_id = cp.policy_id
            WHERE c.name = ?
              AND c.active = TRUE
              AND p.enabled = TRUE
            """;

    // Query 2: Insert a new rate limit policy
    private static final String INSERT_POLICY_SQL = """
            INSERT INTO rate_limit_policies (
                name, algorithm, request_limit, window_seconds,
                refill_tokens, refill_duration_millis, enabled
            ) VALUES (?, ?, ?, ?, ?, ?, ?)
            """;

    // Query 3: Assign a policy to a client (or update if already assigned)
    private static final String ASSIGN_POLICY_SQL = """
            INSERT INTO client_policies (client_id, policy_id)
            VALUES (?, ?)
            ON DUPLICATE KEY UPDATE policy_id = VALUES(policy_id), assigned_at = CURRENT_TIMESTAMP
            """;

    // Query 4: Update an existing policy's parameters
    private static final String UPDATE_POLICY_SQL = """
            UPDATE rate_limit_policies
            SET request_limit = ?,
                window_seconds = ?,
                refill_tokens = ?,
                refill_duration_millis = ?
            WHERE policy_id = ?
            """;

    // Query 5: Find a policy by its primary key ID
    private static final String FIND_POLICY_BY_ID_SQL = """
            SELECT policy_id,
                   name,
                   algorithm,
                   request_limit,
                   window_seconds,
                   refill_tokens,
                   refill_duration_millis,
                   enabled
            FROM rate_limit_policies
            WHERE policy_id = ?
            """;

    // Query 6: List all policies with any assigned client names
    private static final String FIND_ALL_POLICIES_SQL = """
            SELECT p.policy_id,
                   p.name,
                   p.algorithm,
                   p.request_limit,
                   p.window_seconds,
                   p.refill_tokens,
                   p.refill_duration_millis,
                   p.enabled,
                   p.created_at,
                   c.name AS assigned_client_name
            FROM rate_limit_policies p
            LEFT JOIN client_policies cp ON cp.policy_id = p.policy_id
            LEFT JOIN clients c ON c.client_id = cp.client_id
            ORDER BY p.policy_id DESC
            """;

    // Query 7: Update full policy fields including name, algorithm, and enabled flag
    private static final String UPDATE_POLICY_FULL_SQL = """
            UPDATE rate_limit_policies
            SET name = ?,
                algorithm = ?,
                request_limit = ?,
                window_seconds = ?,
                refill_tokens = ?,
                refill_duration_millis = ?,
                enabled = ?
            WHERE policy_id = ?
            """;

    // Query 8: Check if policy is currently assigned to any client
    private static final String COUNT_POLICY_ASSIGNMENTS_SQL = """
            SELECT COUNT(*) FROM client_policies WHERE policy_id = ?
            """;

    // Query 9: List client names assigned to a policy (for cache invalidation)
    private static final String FIND_ASSIGNED_CLIENTS_SQL = """
            SELECT c.name
            FROM client_policies cp
            JOIN clients c ON c.client_id = cp.client_id
            WHERE cp.policy_id = ?
            """;

    // Query 10: Delete an unassigned policy
    private static final String DELETE_POLICY_SQL = """
            DELETE FROM rate_limit_policies WHERE policy_id = ?
            """;

    public record PolicyView(
            long policyId,
            String name,
            AlgorithmType algorithm,
            int requestLimit,
            int windowSeconds,
            Integer refillTokens,
            Long refillDurationMillis,
            boolean enabled,
            Instant createdAt,
            List<String> assignedClients
    ) {}

    public Optional<RateLimitPolicy> findActivePolicy(Connection connection, String clientId) throws SQLException {
        if (connection == null) {
            throw new IllegalArgumentException("Database connection is required");
        }
        if (clientId == null || clientId.isBlank()) {
            throw new IllegalArgumentException("Client ID is required");
        }

        try (PreparedStatement statement = connection.prepareStatement(FIND_ACTIVE_POLICY_SQL)) {
            statement.setString(1, clientId.trim());

            try (ResultSet resultSet = statement.executeQuery()) {
                if (!resultSet.next()) {
                    return Optional.empty();
                }

                return Optional.of(mapPolicy(resultSet));
            }
        }
    }

    public long createPolicy(Connection connection, String name, RateLimitPolicy policy) throws SQLException {
        if (connection == null) {
            throw new IllegalArgumentException("Database connection is required");
        }
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Policy name is required");
        }
        if (policy == null) {
            throw new IllegalArgumentException("Policy object is required");
        }

        try (PreparedStatement statement = connection.prepareStatement(INSERT_POLICY_SQL, Statement.RETURN_GENERATED_KEYS)) {
            statement.setString(1, name.trim());
            statement.setString(2, policy.getAlgorithmType().name());
            statement.setInt(3, policy.getLimit());

            if (policy.getAlgorithmType() == AlgorithmType.SLIDING_WINDOW) {
                int windowSeconds = (int) Math.max(1L, policy.getWindowDurationMillis() / 1000L);
                statement.setInt(4, windowSeconds);
                statement.setNull(5, Types.INTEGER);
                statement.setNull(6, Types.BIGINT);
            } else {
                statement.setInt(4, 1);
                statement.setInt(5, policy.getRefillTokens());
                statement.setLong(6, policy.getRefillDurationMillis());
            }

            statement.setBoolean(7, policy.isEnabled());
            statement.executeUpdate();

            try (ResultSet keys = statement.getGeneratedKeys()) {
                if (keys.next()) {
                    return keys.getLong(1);
                }
                throw new SQLException("Failed to obtain generated policy_id");
            }
        }
    }

    public boolean assignPolicyToClient(Connection connection, long clientId, long policyId) throws SQLException {
        if (connection == null) {
            throw new IllegalArgumentException("Database connection is required");
        }

        try (PreparedStatement statement = connection.prepareStatement(ASSIGN_POLICY_SQL)) {
            statement.setLong(1, clientId);
            statement.setLong(2, policyId);
            return statement.executeUpdate() > 0;
        }
    }

    public boolean updatePolicy(Connection connection, long policyId, RateLimitPolicy policy) throws SQLException {
        if (connection == null) {
            throw new IllegalArgumentException("Database connection is required");
        }
        if (policy == null) {
            throw new IllegalArgumentException("Policy object is required");
        }

        try (PreparedStatement statement = connection.prepareStatement(UPDATE_POLICY_SQL)) {
            statement.setInt(1, policy.getLimit());
            if (policy.getAlgorithmType() == AlgorithmType.SLIDING_WINDOW) {
                int windowSeconds = (int) Math.max(1L, policy.getWindowDurationMillis() / 1000L);
                statement.setInt(2, windowSeconds);
                statement.setNull(3, Types.INTEGER);
                statement.setNull(4, Types.BIGINT);
            } else {
                statement.setInt(2, 1);
                statement.setInt(3, policy.getRefillTokens());
                statement.setLong(4, policy.getRefillDurationMillis());
            }
            statement.setLong(5, policyId);
            return statement.executeUpdate() > 0;
        }
    }

    public Optional<RateLimitPolicy> findPolicyById(Connection connection, long policyId, String clientName) throws SQLException {
        if (connection == null) {
            throw new IllegalArgumentException("Database connection is required");
        }

        try (PreparedStatement statement = connection.prepareStatement(FIND_POLICY_BY_ID_SQL)) {
            statement.setLong(1, policyId);
            try (ResultSet resultSet = statement.executeQuery()) {
                if (!resultSet.next()) {
                    return Optional.empty();
                }

                String pId = String.valueOf(resultSet.getLong("policy_id"));
                String cName = (clientName != null && !clientName.isBlank()) ? clientName : "client-" + pId;
                AlgorithmType algorithmType = AlgorithmType.valueOf(resultSet.getString("algorithm"));
                int limit = resultSet.getInt("request_limit");

                if (algorithmType == AlgorithmType.SLIDING_WINDOW) {
                    long windowMillis = Math.multiplyExact(resultSet.getLong("window_seconds"), 1000L);
                    return Optional.of(RateLimitPolicy.createSlidingWindowPolicy(pId, cName, limit, windowMillis));
                }

                int refillTokens = resultSet.getInt("refill_tokens");
                long refillDurationMillis = resultSet.getLong("refill_duration_millis");
                return Optional.of(RateLimitPolicy.createTokenBucketPolicy(pId, cName, limit, refillTokens, refillDurationMillis));
            }
        }
    }

    public List<PolicyView> findAllPolicies(Connection connection) throws SQLException {
        if (connection == null) {
            throw new IllegalArgumentException("Database connection is required");
        }

        Map<Long, PolicyView> grouped = new LinkedHashMap<>();
        try (PreparedStatement statement = connection.prepareStatement(FIND_ALL_POLICIES_SQL);
             ResultSet rs = statement.executeQuery()) {
            while (rs.next()) {
                long policyId = rs.getLong("policy_id");
                PolicyView existing = grouped.get(policyId);
                if (existing == null) {
                    int refillTokensVal = rs.getInt("refill_tokens");
                    Integer refillTokens = rs.wasNull() ? null : refillTokensVal;
                    long refillDurationVal = rs.getLong("refill_duration_millis");
                    Long refillDuration = rs.wasNull() ? null : refillDurationVal;
                    Timestamp createdTs = rs.getTimestamp("created_at");

                    existing = new PolicyView(
                            policyId,
                            rs.getString("name"),
                            AlgorithmType.valueOf(rs.getString("algorithm")),
                            rs.getInt("request_limit"),
                            rs.getInt("window_seconds"),
                            refillTokens,
                            refillDuration,
                            rs.getBoolean("enabled"),
                            createdTs != null ? createdTs.toInstant() : Instant.now(),
                            new ArrayList<>()
                    );
                    grouped.put(policyId, existing);
                }

                String assignedClient = rs.getString("assigned_client_name");
                if (assignedClient != null && !assignedClient.isBlank()) {
                    existing.assignedClients().add(assignedClient);
                }
            }
        }
        return new ArrayList<>(grouped.values());
    }

    public boolean updatePolicyFull(Connection connection, long policyId, String name, RateLimitPolicy policy)
            throws SQLException {
        if (connection == null) {
            throw new IllegalArgumentException("Database connection is required");
        }
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Policy name is required");
        }
        if (policy == null) {
            throw new IllegalArgumentException("Policy object is required");
        }

        try (PreparedStatement statement = connection.prepareStatement(UPDATE_POLICY_FULL_SQL)) {
            statement.setString(1, name.trim());
            statement.setString(2, policy.getAlgorithmType().name());
            statement.setInt(3, policy.getLimit());
            if (policy.getAlgorithmType() == AlgorithmType.SLIDING_WINDOW) {
                int windowSeconds = (int) Math.max(1L, policy.getWindowDurationMillis() / 1000L);
                statement.setInt(4, windowSeconds);
                statement.setNull(5, Types.INTEGER);
                statement.setNull(6, Types.BIGINT);
            } else {
                statement.setInt(4, 1);
                statement.setInt(5, policy.getRefillTokens());
                statement.setLong(6, policy.getRefillDurationMillis());
            }
            statement.setBoolean(7, policy.isEnabled());
            statement.setLong(8, policyId);
            return statement.executeUpdate() > 0;
        }
    }

    public boolean isPolicyAssigned(Connection connection, long policyId) throws SQLException {
        if (connection == null) {
            throw new IllegalArgumentException("Database connection is required");
        }

        try (PreparedStatement statement = connection.prepareStatement(COUNT_POLICY_ASSIGNMENTS_SQL)) {
            statement.setLong(1, policyId);
            try (ResultSet rs = statement.executeQuery()) {
                return rs.next() && rs.getInt(1) > 0;
            }
        }
    }

    public List<String> findAssignedClientNames(Connection connection, long policyId) throws SQLException {
        if (connection == null) {
            throw new IllegalArgumentException("Database connection is required");
        }

        List<String> clients = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(FIND_ASSIGNED_CLIENTS_SQL)) {
            statement.setLong(1, policyId);
            try (ResultSet rs = statement.executeQuery()) {
                while (rs.next()) {
                    clients.add(rs.getString("name"));
                }
            }
        }
        return clients;
    }

    public boolean deletePolicyById(Connection connection, long policyId) throws SQLException {
        if (connection == null) {
            throw new IllegalArgumentException("Database connection is required");
        }

        try (PreparedStatement statement = connection.prepareStatement(DELETE_POLICY_SQL)) {
            statement.setLong(1, policyId);
            return statement.executeUpdate() > 0;
        }
    }

    private RateLimitPolicy mapPolicy(ResultSet resultSet) throws SQLException {
        String policyId = String.valueOf(resultSet.getLong("policy_id"));
        String clientId = resultSet.getString("client_name");
        AlgorithmType algorithmType;
        try {
            algorithmType = AlgorithmType.valueOf(resultSet.getString("algorithm"));
        } catch (IllegalArgumentException | NullPointerException exception) {
            throw new SQLException("Policy contains an unsupported algorithm", exception);
        }

        int limit = resultSet.getInt("request_limit");
        if (algorithmType == AlgorithmType.SLIDING_WINDOW) {
            long windowMillis = Math.multiplyExact(resultSet.getLong("window_seconds"), 1_000L);
            return RateLimitPolicy.createSlidingWindowPolicy(policyId, clientId, limit, windowMillis);
        }

        int refillTokens = resultSet.getInt("refill_tokens");
        if (resultSet.wasNull()) {
            throw new SQLException("Token Bucket policy is missing refill_tokens");
        }
        long refillDurationMillis = resultSet.getLong("refill_duration_millis");
        if (resultSet.wasNull()) {
            throw new SQLException("Token Bucket policy is missing refill_duration_millis");
        }
        return RateLimitPolicy.createTokenBucketPolicy(policyId, clientId, limit, refillTokens, refillDurationMillis);
    }
}
