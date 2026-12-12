package com.throttlix.dao;

import com.throttlix.model.RequestLog;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * JDBC Data Access Object for persisting and querying API gateway request logs and dashboard analytics.
 */
public class RequestLogDAO {

    private static final String INSERT_LOG_SQL = """
            INSERT INTO request_logs (
                request_id, client_id, api_key_id, endpoint, http_method,
                status_code, algorithm, allowed, latency_ms
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
            """;

    private static final String BASE_SELECT_SQL = """
            SELECT l.log_id,
                   l.request_id,
                   l.client_id,
                   c.name AS client_name,
                   l.api_key_id,
                   k.name AS api_key_name,
                   l.endpoint,
                   l.http_method,
                   l.status_code,
                   l.algorithm,
                   l.allowed,
                   l.latency_ms,
                   l.requested_at
            FROM request_logs l
            LEFT JOIN clients c ON c.client_id = l.client_id
            LEFT JOIN api_keys k ON k.api_key_id = l.api_key_id
            WHERE 1=1
            """;

    private static final String BASE_COUNT_SQL = """
            SELECT COUNT(*)
            FROM request_logs l
            LEFT JOIN clients c ON c.client_id = l.client_id
            LEFT JOIN api_keys k ON k.api_key_id = l.api_key_id
            WHERE 1=1
            """;

    private static final String SUMMARY_STATS_SQL = """
            SELECT COUNT(*) AS total_requests,
                   COALESCE(SUM(CASE WHEN allowed = TRUE THEN 1 ELSE 0 END), 0) AS successful_requests,
                   COALESCE(SUM(CASE WHEN status_code = 429 THEN 1 ELSE 0 END), 0) AS blocked_requests
            FROM request_logs
            """;

    private static final String ACTIVE_KEYS_COUNT_SQL = """
            SELECT COUNT(*) FROM api_keys WHERE active = TRUE
            """;

    private static final String ALGORITHM_STATS_SQL = """
            SELECT COALESCE(algorithm, 'NONE') AS algorithm,
                   COUNT(*) AS total,
                   COALESCE(SUM(CASE WHEN allowed = TRUE THEN 1 ELSE 0 END), 0) AS allowed_count,
                   COALESCE(SUM(CASE WHEN status_code = 429 THEN 1 ELSE 0 END), 0) AS rejected_count
            FROM request_logs
            GROUP BY COALESCE(algorithm, 'NONE')
            ORDER BY total DESC
            """;

    private static final String ENDPOINT_STATS_SQL = """
            SELECT endpoint,
                   COUNT(*) AS total,
                   COALESCE(SUM(CASE WHEN allowed = TRUE THEN 1 ELSE 0 END), 0) AS allowed_count,
                   COALESCE(SUM(CASE WHEN status_code = 429 THEN 1 ELSE 0 END), 0) AS rejected_count
            FROM request_logs
            GROUP BY endpoint
            ORDER BY total DESC
            LIMIT 10
            """;

    private static final String CLIENT_USAGE_SQL = """
            SELECT COALESCE(c.name, 'unauthenticated') AS client_name,
                   COUNT(*) AS total,
                   COALESCE(SUM(CASE WHEN l.allowed = TRUE THEN 1 ELSE 0 END), 0) AS allowed_count,
                   COALESCE(SUM(CASE WHEN l.status_code = 429 THEN 1 ELSE 0 END), 0) AS rejected_count
            FROM request_logs l
            LEFT JOIN clients c ON c.client_id = l.client_id
            GROUP BY COALESCE(c.name, 'unauthenticated')
            ORDER BY total DESC
            LIMIT 10
            """;

    private static final String VOLUME_OVER_TIME_SQL = """
            SELECT DATE_FORMAT(requested_at, '%H:%i:%s') AS bucket_time,
                   COUNT(*) AS total,
                   COALESCE(SUM(CASE WHEN allowed = TRUE THEN 1 ELSE 0 END), 0) AS allowed_count,
                   COALESCE(SUM(CASE WHEN status_code = 429 THEN 1 ELSE 0 END), 0) AS rejected_count,
                   ROUND(AVG(latency_ms)) AS avg_latency_ms
            FROM request_logs
            GROUP BY DATE_FORMAT(requested_at, '%H:%i:%s'), UNIX_TIMESTAMP(requested_at)
            ORDER BY UNIX_TIMESTAMP(requested_at) DESC
            LIMIT 25
            """;

    public long insertLog(
            Connection connection,
            String requestId,
            Long clientId,
            Long apiKeyId,
            String endpoint,
            String httpMethod,
            int statusCode,
            String algorithm,
            boolean allowed,
            int latencyMs) throws SQLException {
        if (connection == null) {
            throw new IllegalArgumentException("Database connection is required");
        }

        try (PreparedStatement ps = connection.prepareStatement(INSERT_LOG_SQL, Statement.RETURN_GENERATED_KEYS)) {
            if (requestId != null && !requestId.isBlank()) {
                ps.setString(1, requestId);
            } else {
                ps.setNull(1, Types.VARCHAR);
            }

            if (clientId != null) {
                ps.setLong(2, clientId);
            } else {
                ps.setNull(2, Types.BIGINT);
            }

            if (apiKeyId != null) {
                ps.setLong(3, apiKeyId);
            } else {
                ps.setNull(3, Types.BIGINT);
            }

            ps.setString(4, endpoint != null ? endpoint : "/api/unknown");
            ps.setString(5, httpMethod != null ? httpMethod : "GET");
            ps.setInt(6, statusCode);

            if (algorithm != null && !algorithm.isBlank()) {
                ps.setString(7, algorithm);
            } else {
                ps.setNull(7, Types.VARCHAR);
            }

            ps.setBoolean(8, allowed);
            ps.setInt(9, Math.max(0, latencyMs));
            ps.executeUpdate();

            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    return keys.getLong(1);
                }
                return 0L;
            }
        }
    }

    public List<RequestLog> findLogs(
            Connection connection,
            String search,
            String statusFilter,
            String endpoint,
            String algorithm,
            int limit,
            int offset) throws SQLException {
        if (connection == null) {
            throw new IllegalArgumentException("Database connection is required");
        }

        StringBuilder sql = new StringBuilder(BASE_SELECT_SQL);
        List<Object> params = new ArrayList<>();
        appendFilters(sql, params, search, statusFilter, endpoint, algorithm);
        sql.append(" ORDER BY l.log_id DESC LIMIT ? OFFSET ?");
        params.add(limit);
        params.add(offset);

        List<RequestLog> logs = new ArrayList<>();
        try (PreparedStatement ps = connection.prepareStatement(sql.toString())) {
            bindParams(ps, params);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    logs.add(mapLog(rs));
                }
            }
        }
        return logs;
    }

    public long countLogs(Connection connection, String search, String statusFilter, String endpoint, String algorithm)
            throws SQLException {
        if (connection == null) {
            throw new IllegalArgumentException("Database connection is required");
        }

        StringBuilder sql = new StringBuilder(BASE_COUNT_SQL);
        List<Object> params = new ArrayList<>();
        appendFilters(sql, params, search, statusFilter, endpoint, algorithm);

        try (PreparedStatement ps = connection.prepareStatement(sql.toString())) {
            bindParams(ps, params);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getLong(1) : 0L;
            }
        }
    }

    public DashboardAnalytics getDashboardAnalytics(Connection connection) throws SQLException {
        if (connection == null) {
            throw new IllegalArgumentException("Database connection is required");
        }

        long totalRequests = 0;
        long successfulRequests = 0;
        long blockedRequests = 0;
        long activeApiKeys = 0;

        try (PreparedStatement ps = connection.prepareStatement(SUMMARY_STATS_SQL);
             ResultSet rs = ps.executeQuery()) {
            if (rs.next()) {
                totalRequests = rs.getLong("total_requests");
                successfulRequests = rs.getLong("successful_requests");
                blockedRequests = rs.getLong("blocked_requests");
            }
        }

        try (PreparedStatement ps = connection.prepareStatement(ACTIVE_KEYS_COUNT_SQL);
             ResultSet rs = ps.executeQuery()) {
            if (rs.next()) {
                activeApiKeys = rs.getLong(1);
            }
        }

        List<AlgorithmStat> algorithmStats = new ArrayList<>();
        try (PreparedStatement ps = connection.prepareStatement(ALGORITHM_STATS_SQL);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                algorithmStats.add(new AlgorithmStat(
                        rs.getString("algorithm"),
                        rs.getLong("total"),
                        rs.getLong("allowed_count"),
                        rs.getLong("rejected_count")
                ));
            }
        }

        List<EndpointStat> topEndpoints = new ArrayList<>();
        try (PreparedStatement ps = connection.prepareStatement(ENDPOINT_STATS_SQL);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                topEndpoints.add(new EndpointStat(
                        rs.getString("endpoint"),
                        rs.getLong("total"),
                        rs.getLong("allowed_count"),
                        rs.getLong("rejected_count")
                ));
            }
        }

        List<ClientStat> clientUsage = new ArrayList<>();
        try (PreparedStatement ps = connection.prepareStatement(CLIENT_USAGE_SQL);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                clientUsage.add(new ClientStat(
                        rs.getString("client_name"),
                        rs.getLong("total"),
                        rs.getLong("allowed_count"),
                        rs.getLong("rejected_count")
                ));
            }
        }

        List<TimeBucketStat> volumeDesc = new ArrayList<>();
        try (PreparedStatement ps = connection.prepareStatement(VOLUME_OVER_TIME_SQL);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                volumeDesc.add(new TimeBucketStat(
                        rs.getString("bucket_time"),
                        rs.getLong("total"),
                        rs.getLong("allowed_count"),
                        rs.getLong("rejected_count"),
                        rs.getLong("avg_latency_ms")
                ));
            }
        }
        List<TimeBucketStat> volumeChronological = new ArrayList<>(volumeDesc.size());
        for (int i = volumeDesc.size() - 1; i >= 0; i--) {
            volumeChronological.add(volumeDesc.get(i));
        }

        return new DashboardAnalytics(
                totalRequests,
                successfulRequests,
                blockedRequests,
                activeApiKeys,
                algorithmStats,
                topEndpoints,
                clientUsage,
                volumeChronological
        );
    }

    private static void appendFilters(
            StringBuilder sql,
            List<Object> params,
            String search,
            String statusFilter,
            String endpoint,
            String algorithm) {
        if (endpoint != null && !endpoint.isBlank() && !"ALL".equalsIgnoreCase(endpoint.trim())) {
            sql.append(" AND l.endpoint = ?");
            params.add(endpoint.trim());
        }

        if (algorithm != null && !algorithm.isBlank() && !"ALL".equalsIgnoreCase(algorithm.trim())) {
            String alg = algorithm.trim().toUpperCase();
            if ("NONE".equals(alg)) {
                sql.append(" AND l.algorithm IS NULL");
            } else {
                sql.append(" AND l.algorithm = ?");
                params.add(alg);
            }
        }

        if (statusFilter != null && !statusFilter.isBlank() && !"ALL".equalsIgnoreCase(statusFilter.trim())) {
            String sf = statusFilter.trim().toUpperCase();
            switch (sf) {
                case "200" -> sql.append(" AND l.status_code = 200");
                case "429" -> sql.append(" AND l.status_code = 429");
                case "AUTH" -> sql.append(" AND l.status_code IN (401, 403)");
                case "OTHER" -> sql.append(" AND l.status_code NOT IN (200, 429, 401, 403)");
                default -> {
                    try {
                        int code = Integer.parseInt(sf);
                        sql.append(" AND l.status_code = ?");
                        params.add(code);
                    } catch (NumberFormatException ignored) {
                        // Ignore invalid status filter
                    }
                }
            }
        }

        if (search != null && !search.isBlank()) {
            String like = "%" + search.trim().toLowerCase() + "%";
            sql.append(" AND (LOWER(COALESCE(c.name, '')) LIKE ? OR LOWER(COALESCE(k.name, '')) LIKE ? OR LOWER(l.endpoint) LIKE ? OR LOWER(COALESCE(l.algorithm, '')) LIKE ? OR LOWER(COALESCE(l.request_id, '')) LIKE ?)");
            for (int i = 0; i < 5; i++) {
                params.add(like);
            }
        }
    }

    private static void bindParams(PreparedStatement ps, List<Object> params) throws SQLException {
        for (int i = 0; i < params.size(); i++) {
            Object val = params.get(i);
            if (val instanceof Integer intVal) {
                ps.setInt(i + 1, intVal);
            } else {
                ps.setString(i + 1, String.valueOf(val));
            }
        }
    }

    private static RequestLog mapLog(ResultSet rs) throws SQLException {
        long clientIdVal = rs.getLong("client_id");
        Long clientId = rs.wasNull() ? null : clientIdVal;

        long apiKeyIdVal = rs.getLong("api_key_id");
        Long apiKeyId = rs.wasNull() ? null : apiKeyIdVal;

        Timestamp ts = rs.getTimestamp("requested_at");
        return new RequestLog(
                rs.getLong("log_id"),
                rs.getString("request_id"),
                clientId,
                rs.getString("client_name"),
                apiKeyId,
                rs.getString("api_key_name"),
                rs.getString("endpoint"),
                rs.getString("http_method"),
                rs.getInt("status_code"),
                rs.getString("algorithm"),
                rs.getBoolean("allowed"),
                rs.getInt("latency_ms"),
                ts != null ? ts.toInstant() : Instant.now()
        );
    }

    public record AlgorithmStat(String algorithm, long total, long allowed, long rejected) {}

    public record EndpointStat(String endpoint, long total, long allowed, long rejected) {}

    public record ClientStat(String clientName, long total, long allowed, long rejected) {}

    public record TimeBucketStat(String time, long total, long allowed, long rejected, long avgLatencyMs) {}

    public record DashboardAnalytics(
            long totalRequests,
            long successfulRequests,
            long blockedRequests,
            long activeApiKeys,
            List<AlgorithmStat> algorithmStats,
            List<EndpointStat> topEndpoints,
            List<ClientStat> clientUsage,
            List<TimeBucketStat> volumeOverTime
    ) {}
}
