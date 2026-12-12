package com.throttlix.service;

import com.throttlix.algorithm.slidingwindow.SlidingWindow;
import com.throttlix.algorithm.tokenbucket.TokenBucketRateLimiter;
import com.throttlix.core.AlgorithmType;
import com.throttlix.core.RateLimitPolicy;
import com.throttlix.core.RateLimitResult;
import com.throttlix.core.RateLimiter;
import com.throttlix.dao.RateLimitPolicyDAO;
import com.throttlix.database.DatabaseConfig;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.logging.Level;
import java.util.logging.Logger;

public class RateLimiterService {

    private static final Logger LOGGER = Logger.getLogger(RateLimiterService.class.getName());

    private final RateLimiter tokenBucketLimiter;
    private final RateLimiter slidingWindowLimiter;
    private final RateLimitPolicyDAO policyDAO;
    private final DatabaseConfig databaseConfig;
    private final ConcurrentMap<String, RateLimitPolicy> explicitPolicies = new ConcurrentHashMap<>();
    private final ConcurrentMap<String, RateLimitPolicy> dbPolicyCache = new ConcurrentHashMap<>();
    private final ConcurrentMap<String, RateLimitPolicy> defaultFallbackPolicies = new ConcurrentHashMap<>();

    public RateLimiterService() {
        this(new TokenBucketRateLimiter(), new SlidingWindow(), new RateLimitPolicyDAO(), new DatabaseConfig());
    }

    public RateLimiterService(RateLimiter tokenBucketLimiter, RateLimiter slidingWindowLimiter) {
        this(tokenBucketLimiter, slidingWindowLimiter, new RateLimitPolicyDAO(), new DatabaseConfig());
    }

    public RateLimiterService(RateLimiter tokenBucketLimiter, RateLimiter slidingWindowLimiter,
                              RateLimitPolicyDAO policyDAO, DatabaseConfig databaseConfig) {
        this.tokenBucketLimiter = tokenBucketLimiter;
        this.slidingWindowLimiter = slidingWindowLimiter;
        this.policyDAO = policyDAO;
        this.databaseConfig = databaseConfig;
        loadDefaultPolicies();
    }

    private void loadDefaultPolicies() {
        defaultFallbackPolicies.put("client-analytics", RateLimitPolicy.createTokenBucketPolicy(
                "pol-analytics", "client-analytics", 10, 5, 1000
        ));
        defaultFallbackPolicies.put("client-mobile", RateLimitPolicy.createSlidingWindowPolicy(
                "pol-mobile", "client-mobile", 5, 10000
        ));
    }

    public RateLimitPolicy getPolicy(String clientId) {
        if (clientId == null || clientId.isBlank()) {
            return null;
        }

        String cleanId = clientId.trim();

        // 1. Check explicitly registered in-memory policies (used by tests / overrides)
        RateLimitPolicy explicit = explicitPolicies.get(cleanId);
        if (explicit != null) {
            return explicit;
        }

        // 2. Check cached DB policy
        RateLimitPolicy cachedDb = dbPolicyCache.get(cleanId);
        if (cachedDb != null) {
            return cachedDb;
        }

        // 3. Query active policy from MySQL database
        if (policyDAO != null && databaseConfig != null) {
            try (Connection connection = databaseConfig.getConnection()) {
                Optional<RateLimitPolicy> dbPolicy = policyDAO.findActivePolicy(connection, cleanId);
                if (dbPolicy.isPresent()) {
                    RateLimitPolicy policy = dbPolicy.get();
                    dbPolicyCache.put(cleanId, policy);
                    return policy;
                }
            } catch (SQLException e) {
                LOGGER.log(Level.WARNING, () -> "MySQL policy retrieval failed for client: " + cleanId + " (" + e.getMessage() + ")");
            }
        }

        // 4. Fallback to built-in development defaults when DB has no policy or is offline
        return defaultFallbackPolicies.get(cleanId);
    }

    public void registerPolicy(RateLimitPolicy policy) {
        if (policy != null && policy.getClientId() != null) {
            explicitPolicies.put(policy.getClientId(), policy);
        }
    }

    public void evictClientPolicy(String clientId) {
        if (clientId != null && !clientId.isBlank()) {
            String cleanId = clientId.trim();
            explicitPolicies.remove(cleanId);
            dbPolicyCache.remove(cleanId);
        }
    }

    public RateLimitResult evaluate(String clientId, long currentTimeMillis) {
        RateLimitPolicy policy = getPolicy(clientId);
        if (policy == null) {
            return RateLimitResult.reject(0.0, null, "No rate limit policy found");
        }

        // Choose the algorithm configured for this client
        if (policy.getAlgorithmType() == AlgorithmType.SLIDING_WINDOW) {
            return slidingWindowLimiter.allowRequest(policy, currentTimeMillis);
        }

        return tokenBucketLimiter.allowRequest(policy, currentTimeMillis);
    }
}
