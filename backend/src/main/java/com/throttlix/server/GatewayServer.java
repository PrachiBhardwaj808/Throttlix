package com.throttlix.server;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;
import com.throttlix.auth.ApiKeyAuthService;
import com.throttlix.core.AlgorithmType;
import com.throttlix.core.RateLimitPolicy;
import com.throttlix.core.RateLimitResult;
import com.throttlix.dao.RateLimitPolicyDAO.PolicyView;
import com.throttlix.database.DatabaseConfig;
import com.throttlix.service.ApiKeyManagementService;
import com.throttlix.service.ApiKeyManagementService.GeneratedApiKey;
import com.throttlix.service.ApiKeyManagementService.ResourceNotFoundException;
import com.throttlix.service.ApiKeyManagementService.RevokeResult;
import com.throttlix.service.PolicyManagementService;
import com.throttlix.service.PolicyManagementService.PolicyInUseException;
import com.throttlix.service.RateLimiterService;
import com.throttlix.service.RequestLogService;
import com.throttlix.util.ManagementJsonSupport;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Embedded HTTP API Gateway Server for Throttlix.
 * Runs on standard Java 21 without external application server dependencies.
 * Dispatches incoming HTTP requests through real authentication and rate limiting pipelines.
 */
public class GatewayServer {

    // ANSI Colors for Console Output
    // ANSI colors disabled for clean terminal output
    private static final String RESET = "";
    private static final String CYAN = "";
    private static final String GREEN = "";
    private static final String RED = "";
    private static final String YELLOW = "";
    private static final String BOLD = "";
    private static final String DIM = "";

    private final int port;
    private final ApiKeyAuthService authService;
    private final RateLimiterService rateLimiterService;
    private final ApiKeyManagementService managementService;
    private final PolicyManagementService policyService;
    private final RequestLogService logService;
    private final DatabaseConfig databaseConfig;
    private final boolean verboseLogging;

    private HttpServer server;
    private final AtomicLong requestCounter = new AtomicLong(1000);

    public GatewayServer(int port) {
        this(port, new ApiKeyAuthService(), new RateLimiterService(), new DatabaseConfig(), true);
    }

    public GatewayServer(int port, ApiKeyAuthService authService, RateLimiterService rateLimiterService,
                         DatabaseConfig databaseConfig, boolean verboseLogging) {
        this(port, authService, rateLimiterService, new ApiKeyManagementService(),
                new PolicyManagementService(rateLimiterService), new RequestLogService(),
                databaseConfig, verboseLogging);
    }

    public GatewayServer(int port, ApiKeyAuthService authService, RateLimiterService rateLimiterService,
                         ApiKeyManagementService managementService, DatabaseConfig databaseConfig,
                         boolean verboseLogging) {
        this(port, authService, rateLimiterService, managementService,
                new PolicyManagementService(rateLimiterService), new RequestLogService(),
                databaseConfig, verboseLogging);
    }

    public GatewayServer(int port, ApiKeyAuthService authService, RateLimiterService rateLimiterService,
                         ApiKeyManagementService managementService, PolicyManagementService policyService,
                         RequestLogService logService, DatabaseConfig databaseConfig, boolean verboseLogging) {
        this.port = port;
        this.authService = authService;
        this.rateLimiterService = rateLimiterService;
        this.managementService = managementService;
        this.policyService = policyService;
        this.logService = logService;
        this.databaseConfig = databaseConfig;
        this.verboseLogging = verboseLogging;
    }

    /**
     * Starts the embedded Gateway HTTP server.
     */
    public synchronized void start() throws IOException {
        if (server != null) {
            return;
        }

        server = HttpServer.create(new InetSocketAddress(port), 0);

        // Register request handler for all /api/ endpoints
        server.createContext("/api", new GatewayHttpHandler());

        // Use Java 21 virtual threads for high-throughput concurrency
        server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        server.start();

        if (verboseLogging) {
            printServerStartupBanner();
        }
    }

    /**
     * Stops the embedded Gateway HTTP server.
     */
    public synchronized void stop(int delaySeconds) {
        if (server != null) {
            server.stop(delaySeconds);
            server = null;
            if (verboseLogging) {
                System.out.println(YELLOW + "[GATEWAY SERVER] Server stopped." + RESET);
            }
        }
    }

    public int getPort() {
        if (server != null) {
            return server.getAddress().getPort();
        }
        return port;
    }

    private void printServerStartupBanner() {
        boolean dbConnected = false;
        try {
            dbConnected = databaseConfig.testConnection();
        } catch (Exception ignored) {
            // Handled gracefully below
        }

        System.out.println();
        System.out.println(CYAN + BOLD + "================================================================================" + RESET);
        System.out.println(CYAN + BOLD + "                      THROTTLIX GATEWAY SERVER (v1.0.0)                         " + RESET);
        System.out.println(CYAN + "                     Intelligent API Traffic Management                         " + RESET);
        System.out.println(CYAN + BOLD + "================================================================================" + RESET);
        System.out.println(GREEN + "  [STATUS]    " + RESET + "Gateway Server LIVE on " + BOLD + "http://localhost:" + getPort() + RESET);
        System.out.println(CYAN + "  [ENGINE]    " + RESET + "Java 21 Virtual Threads Dispatcher Active");
        if (dbConnected) {
            System.out.println(GREEN + "  [DATABASE]  " + RESET + "MySQL Connected (" + databaseConfig.getMaskedUrl() + ")");
        } else {
            System.out.println(YELLOW + "  [DATABASE]  " + RESET + "MySQL Offline — Standalone In-Memory Development Store Active");
        }
        System.out.println(CYAN + "  [POLICIES]  " + RESET + "Token Bucket & Sliding Window Algorithms Initialized");
        System.out.println(DIM + "  [ENDPOINTS] " + RESET + "/api/products, /api/users, /api/limit, /api/health");
        System.out.println(DIM + "  [DEMO KEYS] " + RESET + "thx-test-key-1 (Token Bucket), thx-test-key-2 (Sliding Window)");
        System.out.println(CYAN + "--------------------------------------------------------------------------------" + RESET);
        System.out.println(GREEN + "  Waiting for incoming client requests... (Press Ctrl+C to stop)" + RESET);
        System.out.println(CYAN + "================================================================================" + RESET);
        System.out.println();
    }

    private class GatewayHttpHandler implements HttpHandler {

        @Override
        public void handle(HttpExchange exchange) throws IOException {
            long startTime = System.currentTimeMillis();
            long requestId = requestCounter.incrementAndGet();
            String method = exchange.getRequestMethod().toUpperCase();
            String path = exchange.getRequestURI().getPath();
            String clientIp = exchange.getRemoteAddress().getAddress().getHostAddress();
            String rawApiKey = exchange.getRequestHeaders().getFirst("X-API-Key");
            String maskedKey = maskApiKey(rawApiKey);
            String timestamp = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS").format(new Date());

            addCorsHeaders(exchange);
            if ("OPTIONS".equals(method)) {
                exchange.sendResponseHeaders(204, -1);
                return;
            }

            if ("/api/demo/policy".equals(path)) {
                handleDemoPolicyConfiguration(exchange, method);
                return;
            }

            if (verboseLogging) {
                System.out.println(CYAN + "--------------------------------------------------------------------------------" + RESET);
                System.out.println(BOLD + "[REQUEST RECEIVED]  #REQ-" + requestId + RESET + " at " + timestamp);
                System.out.println("  Method      : " + BOLD + method + RESET);
                System.out.println("  Endpoint    : " + BOLD + path + RESET);
                System.out.println("  Client IP   : " + clientIp);
                System.out.println("  X-API-Key   : " + maskedKey);
            }

            // Public Health Check Endpoint (/api/health)
            if ("/api/health".equals(path)) {
                handleHealthCheck(exchange, requestId, startTime);
                return;
            }

            // Client & API Key Management Endpoints (/api/clients, /api/keys, /api/keys/{id})
            if ("/api/clients".equals(path)) {
                handleClientsManagement(exchange, method, startTime);
                return;
            }

            if ("/api/keys".equals(path) || path.startsWith("/api/keys/")) {
                handleApiKeysManagement(exchange, method, path, startTime);
                return;
            }

            if ("/api/policies".equals(path) || path.startsWith("/api/policies/")) {
                handlePoliciesManagement(exchange, method, path, startTime);
                return;
            }

            if ("/api/logs".equals(path)) {
                handleLogsQuery(exchange, method, startTime);
                return;
            }

            if ("/api/analytics".equals(path) || "/api/stats".equals(path)) {
                handleAnalyticsQuery(exchange, method, startTime);
                return;
            }

            // Validate HTTP Method
            if (!"GET".equals(method) && !"POST".equals(method)) {
                sendError(exchange, 405, "METHOD_NOT_ALLOWED", "HTTP method not allowed on this gateway endpoint", null, 0, 0);
                logGatewayRequest(requestId, rawApiKey, null, path, method, 405, null, false, startTime);
                if (verboseLogging) {
                    System.out.println(RED + "  [GATEWAY REJECT] Method " + method + " not allowed." + RESET);
                }
                return;
            }

            // Step 1: Authentication
            if (verboseLogging) {
                System.out.println();
                System.out.println(CYAN + "  [STEP 1: AUTHENTICATION]" + RESET);
                System.out.println("  Validating API key credentials...");
            }

            if (rawApiKey == null || rawApiKey.trim().isEmpty()) {
                if (verboseLogging) {
                    System.out.println(RED + "  [AUTH RESULT] FAILED: Missing X-API-Key header" + RESET);
                    System.out.println(RED + "  [GATEWAY ACTION] Request BLOCKED with HTTP 401 Unauthorized" + RESET);
                }
                sendError(exchange, 401, "UNAUTHORIZED", "Missing X-API-Key header", null, 0, 0);
                logGatewayRequest(requestId, null, null, path, method, 401, null, false, startTime);
                return;
            }

            String keyHash = ApiKeyAuthService.hashKey(rawApiKey.trim());
            if (verboseLogging) {
                System.out.println("  SHA-256 Hash : " + DIM + (keyHash != null ? keyHash.substring(0, 16) + "..." : "null") + RESET);
            }

            String clientId = authService.authenticate(rawApiKey);
            if (clientId == null) {
                if (verboseLogging) {
                    System.out.println(RED + "  [AUTH RESULT] FAILED: API key not found in MySQL or active store" + RESET);
                    System.out.println(RED + "  [GATEWAY ACTION] Request BLOCKED with HTTP 401 Unauthorized" + RESET);
                }
                sendError(exchange, 401, "UNAUTHORIZED", "Invalid or revoked API key", null, 0, 0);
                logGatewayRequest(requestId, rawApiKey, null, path, method, 401, null, false, startTime);
                return;
            }

            if (verboseLogging) {
                System.out.println(GREEN + "  [AUTH RESULT] SUCCESS: Client authenticated -> " + BOLD + clientId + RESET);
            }

            // Step 2: Rate Limit Policy Lookup & Evaluation
            if (verboseLogging) {
                System.out.println();
                System.out.println(CYAN + "  [STEP 2: RATE LIMIT POLICY EVALUATION]" + RESET);
                System.out.println("  Looking up active policy for client: " + clientId + "...");
            }

            RateLimitPolicy policy = rateLimiterService.getPolicy(clientId);
            if (policy == null) {
                if (verboseLogging) {
                    System.out.println(RED + "  [POLICY ERROR] No active rate-limiting policy found for client" + RESET);
                }
                sendError(exchange, 400, "BAD_REQUEST", "Invalid or missing rate limit policy", null, 0, 0);
                logGatewayRequest(requestId, rawApiKey, clientId, path, method, 400, null, false, startTime);
                return;
            }

            if (verboseLogging) {
                System.out.println("  Policy Name  : " + policy.getPolicyId());
                System.out.println("  Algorithm    : " + BOLD + policy.getAlgorithmType() + RESET);
                if (policy.getAlgorithmType() == AlgorithmType.TOKEN_BUCKET) {
                    System.out.println("  Capacity     : " + policy.getLimit() + " tokens (Refill: "
                            + policy.getRefillTokens() + " tokens / " + policy.getRefillDurationMillis() + " ms)");
                } else {
                    System.out.println("  Limit        : " + policy.getLimit() + " requests per "
                            + policy.getWindowDurationMillis() + " ms");
                }
            }

            long currentTimeMillis = System.currentTimeMillis();
            RateLimitResult result = rateLimiterService.evaluate(clientId, currentTimeMillis);

            if (result == null) {
                sendError(exchange, 500, "ERROR", "Rate limit evaluation failed internally", null, 0, 0);
                return;
            }

            long remaining = (long) Math.max(0, Math.floor(result.getRemainingCapacity()));

            // Step 3: Gateway Decision & Routing
            if (verboseLogging) {
                System.out.println();
                System.out.println(CYAN + "  [STEP 3: GATEWAY DECISION & FORWARDING]" + RESET);
            }

            if (!result.isAllowed()) {
                Long retryAfterMs = result.getRetryAfterMillis();
                long retrySeconds = (retryAfterMs != null && retryAfterMs > 0)
                        ? (long) Math.ceil(retryAfterMs / 1000.0)
                        : 1;

                if (verboseLogging) {
                    System.out.println(RED + BOLD + "  [DECISION] REJECTED (HTTP 429 Too Many Requests)" + RESET);
                    System.out.println(RED + "  Reason      : " + result.getMessage() + RESET);
                    System.out.println(YELLOW + "  Remaining   : 0 tokens / requests" + RESET);
                    System.out.println(YELLOW + "  Retry-After : " + retryAfterMs + " ms (" + retrySeconds + " s)" + RESET);
                    System.out.println(RED + "  [GATEWAY ACTION] Request INTERCEPTED & BLOCKED. Upstream NOT called." + RESET);
                }

                sendError(exchange, 429, "REJECTED", result.getMessage(), clientId, remaining, retrySeconds);
                logGatewayRequest(requestId, rawApiKey, clientId, path, method, 429,
                        policy.getAlgorithmType().name(), false, startTime);
                printRequestCompletedFooter(429, startTime);
                return;
            }

            if (verboseLogging) {
                System.out.println(GREEN + BOLD + "  [DECISION] ALLOWED (HTTP 200 OK)" + RESET);
                System.out.println(GREEN + "  Remaining   : " + remaining + " tokens / requests" + RESET);
                System.out.println(CYAN + "  [GATEWAY ACTION] Forwarding request to upstream service for " + path + "..." + RESET);
            }

            // Step 4: Upstream Execution & Response Dispatching
            String upstreamData = executeUpstreamMock(path, clientId, requestId);

            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.getResponseHeaders().set("X-RateLimit-Limit", String.valueOf(policy.getLimit()));
            exchange.getResponseHeaders().set("X-RateLimit-Remaining", String.valueOf(remaining));

            String responseBody = String.format(
                    "{\"status\":\"ALLOWED\",\"requestId\":\"REQ-%d\",\"clientId\":\"%s\",\"endpoint\":\"%s\",\"algorithm\":\"%s\",\"limit\":%d,\"remainingCapacity\":%d,\"data\":%s}",
                    requestId,
                    clientId,
                    path,
                    policy.getAlgorithmType().name(),
                    policy.getLimit(),
                    remaining,
                    upstreamData
            );

            byte[] bytes = responseBody.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
            logGatewayRequest(requestId, rawApiKey, clientId, path, method, 200,
                    policy.getAlgorithmType().name(), true, startTime);

            if (verboseLogging) {
                System.out.println();
                System.out.println(CYAN + "  [STEP 4: RESPONSE DISPATCH]" + RESET);
                System.out.println(GREEN + "  Status Code : 200 OK" + RESET);
                System.out.println("  Headers     : X-RateLimit-Limit=" + policy.getLimit()
                        + ", X-RateLimit-Remaining=" + remaining);
                printRequestCompletedFooter(200, startTime);
            }
        }

        private void handleHealthCheck(HttpExchange exchange, long requestId, long startTime) throws IOException {
            String json = String.format(
                    "{\"status\":\"UP\",\"application\":\"Throttlix Gateway\",\"requestId\":\"REQ-%d\",\"timestamp\":\"%s\"}",
                    requestId,
                    new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSZ").format(new Date())
            );
            byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
            if (verboseLogging) {
                System.out.println(GREEN + "  [HEALTH] Health check request answered (200 OK)" + RESET);
                printRequestCompletedFooter(200, startTime);
            }
        }

        private void handleClientsManagement(HttpExchange exchange, String method, long startTime) throws IOException {
            if (!"GET".equals(method)) {
                sendJson(exchange, 405, ManagementJsonSupport.errorToJson("METHOD_NOT_ALLOWED", 405, "Only GET is allowed on /api/clients"));
                return;
            }
            try {
                String json = ManagementJsonSupport.clientsToJson(managementService.listClients());
                sendJson(exchange, 200, json);
                if (verboseLogging) {
                    printRequestCompletedFooter(200, startTime);
                }
            } catch (SQLException e) {
                sendJson(exchange, 500, ManagementJsonSupport.errorToJson("ERROR", 500, "Failed to retrieve clients from database"));
            }
        }

        private void handleApiKeysManagement(HttpExchange exchange, String method, String path, long startTime) throws IOException {
            try {
                if ("/api/keys".equals(path)) {
                    if ("GET".equals(method)) {
                        String json = ManagementJsonSupport.apiKeysToJson(managementService.listApiKeys());
                        sendJson(exchange, 200, json);
                        if (verboseLogging) {
                            printRequestCompletedFooter(200, startTime);
                        }
                        return;
                    }
                    if ("POST".equals(method)) {
                        String body = readRequestBody(exchange.getRequestBody());
                        Map<String, String> fields = ManagementJsonSupport.parseFlatJsonObject(body);
                        String rawClientId = fields.get("clientId");
                        Long clientId = null;
                        if (rawClientId != null && !rawClientId.isBlank()) {
                            try {
                                clientId = Long.parseLong(rawClientId.trim());
                            } catch (NumberFormatException e) {
                                throw new IllegalArgumentException("clientId must be a valid integer");
                            }
                        }
                        GeneratedApiKey created = managementService.generateApiKey(
                                clientId, fields.get("clientName"), fields.get("name"));
                        sendJson(exchange, 201, ManagementJsonSupport.generatedKeyToJson(created));
                        if (verboseLogging) {
                            printRequestCompletedFooter(201, startTime);
                        }
                        return;
                    }
                    sendJson(exchange, 405, ManagementJsonSupport.errorToJson("METHOD_NOT_ALLOWED", 405, "Method not allowed on /api/keys"));
                    return;
                }

                if ("DELETE".equals(method)) {
                    String idStr = path.substring("/api/keys/".length());
                    long apiKeyId;
                    try {
                        apiKeyId = Long.parseLong(idStr);
                    } catch (NumberFormatException e) {
                        sendJson(exchange, 400, ManagementJsonSupport.errorToJson("BAD_REQUEST", 400, "Invalid API key ID: must be a positive integer"));
                        return;
                    }
                    RevokeResult result = managementService.revokeApiKey(apiKeyId);
                    sendJson(exchange, 200, ManagementJsonSupport.revokeResultToJson(result));
                    if (verboseLogging) {
                        printRequestCompletedFooter(200, startTime);
                    }
                    return;
                }

                sendJson(exchange, 405, ManagementJsonSupport.errorToJson("METHOD_NOT_ALLOWED", 405, "Method not allowed on " + path));
            } catch (IllegalArgumentException e) {
                sendJson(exchange, 400, ManagementJsonSupport.errorToJson("BAD_REQUEST", 400, e.getMessage()));
            } catch (ResourceNotFoundException e) {
                sendJson(exchange, 404, ManagementJsonSupport.errorToJson("NOT_FOUND", 404, e.getMessage()));
            } catch (SQLException e) {
                sendJson(exchange, 500, ManagementJsonSupport.errorToJson("ERROR", 500, "Database operation failed: " + e.getMessage()));
            }
        }

        private void handlePoliciesManagement(HttpExchange exchange, String method, String path, long startTime) throws IOException {
            try {
                if ("/api/policies".equals(path)) {
                    if ("GET".equals(method)) {
                        String json = ManagementJsonSupport.policiesToJson(policyService.listPolicies());
                        sendJson(exchange, 200, json);
                        return;
                    }
                    if ("POST".equals(method)) {
                        String body = readRequestBody(exchange.getRequestBody());
                        Map<String, String> fields = ManagementJsonSupport.parseFlatJsonObject(body);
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
                        sendJson(exchange, 201, ManagementJsonSupport.policyResponseToJson("CREATED", created));
                        return;
                    }
                    sendJson(exchange, 405, ManagementJsonSupport.errorToJson("METHOD_NOT_ALLOWED", 405, "Method not allowed on /api/policies"));
                    return;
                }

                if ("POST".equals(method) && path.endsWith("/assign") && path.length() > "/api/policies//assign".length()) {
                    String idStr = path.substring("/api/policies/".length(), path.length() - "/assign".length());
                    long policyId = parsePositiveId(idStr, "policy ID");
                    String body = readRequestBody(exchange.getRequestBody());
                    Map<String, String> fields = ManagementJsonSupport.parseFlatJsonObject(body);
                    long clientId = parseRequiredLong(fields.get("clientId"), "clientId");
                    PolicyView assigned = policyService.assignPolicy(policyId, clientId);
                    sendJson(exchange, 200, ManagementJsonSupport.policyResponseToJson("SUCCESS", assigned));
                    return;
                }

                long policyId = parsePositiveId(path.substring("/api/policies/".length()), "policy ID");
                if ("PUT".equals(method)) {
                    String body = readRequestBody(exchange.getRequestBody());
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
                    sendJson(exchange, 200, ManagementJsonSupport.policyResponseToJson("SUCCESS", updated));
                    return;
                }

                if ("DELETE".equals(method)) {
                    policyService.deletePolicy(policyId);
                    sendJson(exchange, 200, "{\"status\":\"SUCCESS\",\"policyId\":" + policyId + ",\"deleted\":true}");
                    return;
                }

                sendJson(exchange, 405, ManagementJsonSupport.errorToJson("METHOD_NOT_ALLOWED", 405, "Method not allowed on " + path));
            } catch (IllegalArgumentException e) {
                sendJson(exchange, 400, ManagementJsonSupport.errorToJson("BAD_REQUEST", 400, e.getMessage()));
            } catch (ResourceNotFoundException e) {
                sendJson(exchange, 404, ManagementJsonSupport.errorToJson("NOT_FOUND", 404, e.getMessage()));
            } catch (PolicyInUseException e) {
                sendJson(exchange, 409, ManagementJsonSupport.errorToJson("CONFLICT", 409, e.getMessage()));
            } catch (SQLException e) {
                sendJson(exchange, 500, ManagementJsonSupport.errorToJson("ERROR", 500, "Database operation failed: " + e.getMessage()));
            }
        }

        private void handleDemoPolicyConfiguration(HttpExchange exchange, String method) throws IOException {
            if (!"POST".equals(method) && !"GET".equals(method)) {
                sendJson(exchange, 405, ManagementJsonSupport.errorToJson(
                        "METHOD_NOT_ALLOWED", 405, "Only GET and POST are allowed on /api/demo/policy"));
                return;
            }

            String rawApiKey = exchange.getRequestHeaders().getFirst("X-API-Key");
            String clientId = rawApiKey == null ? null : authService.authenticate(rawApiKey);
            if (clientId == null) {
                sendJson(exchange, 401, ManagementJsonSupport.errorToJson(
                        "UNAUTHORIZED", 401, "A valid demo API key is required"));
                return;
            }
            if (!"client-analytics".equals(clientId) && !"client-mobile".equals(clientId)) {
                sendJson(exchange, 403, ManagementJsonSupport.errorToJson(
                        "FORBIDDEN", 403, "Runtime configuration is available only for demo clients"));
                return;
            }

            RateLimitPolicy currentPolicy = rateLimiterService.getPolicy(clientId);
            if (currentPolicy == null) {
                sendJson(exchange, 404, ManagementJsonSupport.errorToJson(
                        "NOT_FOUND", 404, "No rate limit policy is configured for this demo client"));
                return;
            }
            if ("GET".equals(method)) {
                sendJson(exchange, 200, demoPolicySettingsJson(currentPolicy));
                return;
            }

            try {
                Map<String, String> fields = ManagementJsonSupport.parseFlatJsonObject(
                        readRequestBody(exchange.getRequestBody()));
                String limitField = currentPolicy.getAlgorithmType() == AlgorithmType.SLIDING_WINDOW
                        ? fields.get("requestLimit")
                        : fields.get("capacity");
                Integer configuredLimit = parseOptionalInt(limitField);
                int requestLimit = configuredLimit == null ? currentPolicy.getLimit() : configuredLimit;

                RateLimitPolicy updatedPolicy;
                if (currentPolicy.getAlgorithmType() == AlgorithmType.SLIDING_WINDOW) {
                    Long configuredWindowSeconds = parseOptionalLong(fields.get("windowSeconds"));
                    long windowSeconds = configuredWindowSeconds == null
                            ? Math.max(1L, (currentPolicy.getWindowDurationMillis() + 999L) / 1000L)
                            : configuredWindowSeconds;
                    long windowMillis = Math.multiplyExact(windowSeconds, 1000L);
                    updatedPolicy = RateLimitPolicy.createSlidingWindowPolicy(
                            currentPolicy.getPolicyId(), clientId, requestLimit, windowMillis);
                } else {
                    Integer configuredRefillTokens = parseOptionalInt(fields.get("refillTokens"));
                    int refillTokens = configuredRefillTokens == null
                            ? currentPolicy.getRefillTokens()
                            : configuredRefillTokens;
                    Long configuredRefillIntervalSeconds = parseOptionalLong(fields.get("refillIntervalSeconds"));
                    long refillIntervalSeconds = configuredRefillIntervalSeconds == null
                            ? Math.max(1L, (currentPolicy.getRefillDurationMillis() + 999L) / 1000L)
                            : configuredRefillIntervalSeconds;
                    long refillIntervalMillis = Math.multiplyExact(refillIntervalSeconds, 1000L);
                    updatedPolicy = RateLimitPolicy.createTokenBucketPolicy(
                            currentPolicy.getPolicyId(), clientId, requestLimit, refillTokens, refillIntervalMillis);
                }

                rateLimiterService.registerPolicy(updatedPolicy);
                sendJson(exchange, 200, demoPolicySettingsJson(updatedPolicy));
            } catch (IllegalArgumentException | ArithmeticException e) {
                sendJson(exchange, 400, ManagementJsonSupport.errorToJson(
                        "BAD_REQUEST", 400, e.getMessage() == null ? "Invalid rate limit settings" : e.getMessage()));
            }
        }

        private String demoPolicySettingsJson(RateLimitPolicy policy) {
            String settings;
            if (policy.getAlgorithmType() == AlgorithmType.SLIDING_WINDOW) {
                long windowSeconds = Math.max(1L, (policy.getWindowDurationMillis() + 999L) / 1000L);
                settings = "\"requestLimit\":" + policy.getLimit() + ",\"windowSeconds\":" + windowSeconds;
            } else {
                long refillIntervalSeconds = Math.max(1L, (policy.getRefillDurationMillis() + 999L) / 1000L);
                settings = "\"capacity\":" + policy.getLimit()
                        + ",\"refillTokens\":" + policy.getRefillTokens()
                        + ",\"refillIntervalSeconds\":" + refillIntervalSeconds;
            }
            return "{\"status\":\"SUCCESS\",\"clientId\":\"" + policy.getClientId()
                    + "\",\"algorithm\":\"" + policy.getAlgorithmType().name()
                    + "\"," + settings + ",\"scope\":\"server-session\"}";
        }

        private void handleLogsQuery(HttpExchange exchange, String method, long startTime) throws IOException {
            if (!"GET".equals(method)) {
                sendJson(exchange, 405, ManagementJsonSupport.errorToJson("METHOD_NOT_ALLOWED", 405, "Only GET is allowed on /api/logs"));
                return;
            }
            try {
                Map<String, String> params = parseQueryParams(exchange.getRequestURI().getRawQuery());
                int page = parseIntOrDefault(params.get("page"), 1);
                int pageSize = parseIntOrDefault(params.get("pageSize"), 10);
                String json = ManagementJsonSupport.logsToJson(
                        logService.getLogs(params.get("search"), params.get("status"), params.get("endpoint"),
                                params.get("algorithm"), page, pageSize)
                );
                sendJson(exchange, 200, json);
            } catch (SQLException e) {
                sendJson(exchange, 500, ManagementJsonSupport.errorToJson("ERROR", 500, "Failed to retrieve request logs: " + e.getMessage()));
            }
        }

        private void handleAnalyticsQuery(HttpExchange exchange, String method, long startTime) throws IOException {
            if (!"GET".equals(method)) {
                sendJson(exchange, 405, ManagementJsonSupport.errorToJson("METHOD_NOT_ALLOWED", 405, "Only GET is allowed on /api/analytics"));
                return;
            }
            try {
                String json = ManagementJsonSupport.analyticsToJson(logService.getDashboardAnalytics());
                sendJson(exchange, 200, json);
            } catch (SQLException e) {
                sendJson(exchange, 500, ManagementJsonSupport.errorToJson("ERROR", 500, "Failed to retrieve analytics: " + e.getMessage()));
            }
        }

        private void logGatewayRequest(
                long requestId,
                String rawApiKey,
                String clientName,
                String endpoint,
                String method,
                int statusCode,
                String algorithm,
                boolean allowed,
                long startTime) {
            if (logService != null) {
                int latencyMs = (int) Math.max(1L, System.currentTimeMillis() - startTime);
                logService.recordRequest("REQ-" + requestId, rawApiKey, clientName, endpoint, method,
                        statusCode, algorithm, allowed, latencyMs);
            }
        }

        private static Map<String, String> parseQueryParams(String rawQuery) {
            Map<String, String> params = new HashMap<>();
            if (rawQuery == null || rawQuery.isBlank()) {
                return params;
            }
            for (String pair : rawQuery.split("&")) {
                int idx = pair.indexOf('=');
                if (idx > 0) {
                    String key = URLDecoder.decode(pair.substring(0, idx), StandardCharsets.UTF_8);
                    String val = URLDecoder.decode(pair.substring(idx + 1), StandardCharsets.UTF_8);
                    params.put(key, val);
                }
            }
            return params;
        }

        private static int parseIntOrDefault(String raw, int fallback) {
            if (raw == null || raw.isBlank()) return fallback;
            try {
                return Integer.parseInt(raw.trim());
            } catch (NumberFormatException e) {
                return fallback;
            }
        }

        private static long parsePositiveId(String raw, String label) {
            try {
                long id = Long.parseLong(raw.trim());
                if (id <= 0) throw new IllegalArgumentException(label + " must be positive");
                return id;
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("Invalid " + label + ": must be a positive integer");
            }
        }

        private static AlgorithmType parseAlgorithm(String raw) {
            if (raw == null || raw.isBlank()) throw new IllegalArgumentException("algorithm is required");
            try {
                return AlgorithmType.valueOf(raw.trim().toUpperCase());
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException("Unsupported algorithm: " + raw);
            }
        }

        private static int parseRequiredInt(String raw, String field) {
            if (raw == null || raw.isBlank()) throw new IllegalArgumentException(field + " is required");
            try {
                return Integer.parseInt(raw.trim());
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException(field + " must be an integer");
            }
        }

        private static long parseRequiredLong(String raw, String field) {
            if (raw == null || raw.isBlank()) throw new IllegalArgumentException(field + " is required");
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

        private static boolean parseBooleanOrDefault(String raw, boolean fallback) {
            if (raw == null || raw.isBlank()) return fallback;
            return Boolean.parseBoolean(raw.trim());
        }

        private void sendJson(HttpExchange exchange, int statusCode, String json) throws IOException {
            byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(statusCode, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        }

        private void addCorsHeaders(HttpExchange exchange) {
            exchange.getResponseHeaders().set("Access-Control-Allow-Origin", "*");
            exchange.getResponseHeaders().set("Access-Control-Allow-Methods", "GET, POST, PUT, DELETE, OPTIONS");
            exchange.getResponseHeaders().set("Access-Control-Allow-Headers", "Content-Type, X-API-Key");
            exchange.getResponseHeaders().set("Access-Control-Expose-Headers", "X-RateLimit-Limit, X-RateLimit-Remaining, Retry-After");
        }

        private String readRequestBody(InputStream inputStream) throws IOException {
            return new String(inputStream.readAllBytes(), StandardCharsets.UTF_8);
        }

        private void sendError(HttpExchange exchange, int statusCode, String status, String message,
                               String clientId, long remaining, long retryAfterSeconds) throws IOException {
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            if (retryAfterSeconds > 0) {
                exchange.getResponseHeaders().set("Retry-After", String.valueOf(retryAfterSeconds));
            }
            if (clientId != null) {
                exchange.getResponseHeaders().set("X-RateLimit-Remaining", String.valueOf(remaining));
            }

            String json;
            if (retryAfterSeconds > 0) {
                json = String.format(
                        "{\"status\":\"%s\",\"statusCode\":%d,\"clientId\":\"%s\",\"message\":\"%s\",\"remainingCapacity\":%d,\"retryAfterSeconds\":%d}",
                        status, statusCode, clientId != null ? clientId : "unknown", message, remaining, retryAfterSeconds
                );
            } else {
                json = String.format(
                        "{\"status\":\"%s\",\"statusCode\":%d,\"message\":\"%s\"}",
                        status, statusCode, message
                );
            }

            byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(statusCode, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        }

        private String executeUpstreamMock(String path, String clientId, long requestId) {
            if (path.contains("products")) {
                return "[{\"id\":101,\"name\":\"Cloud Microservice API\",\"tier\":\"Enterprise\"},{\"id\":102,\"name\":\"Event Stream Processor\",\"tier\":\"Standard\"}]";
            } else if (path.contains("users")) {
                return "[{\"userId\":1,\"username\":\"lead-architect\",\"role\":\"Admin\"},{\"userId\":2,\"username\":\"api-client\",\"role\":\"User\"}]";
            } else if (path.contains("limit")) {
                return "{\"telemetry\":\"Rate limit evaluation successful\",\"timestamp\":" + System.currentTimeMillis() + "}";
            } else {
                return "{\"resource\":\"" + path + "\",\"processedBy\":\"Throttlix Gateway Upstream\"}";
            }
        }

        private void printRequestCompletedFooter(int statusCode, long startTime) {
            long latency = System.currentTimeMillis() - startTime;
            String color = statusCode == 200 ? GREEN : (statusCode == 429 ? YELLOW : RED);
            System.out.println("  Duration    : " + latency + " ms");
            System.out.println(color + "  [COMPLETED] Handled request with HTTP " + statusCode + RESET);
            System.out.println(CYAN + "--------------------------------------------------------------------------------" + RESET);
            System.out.println();
        }
    }

    private static String maskApiKey(String key) {
        if (key == null || key.isBlank()) {
            return "[MISSING]";
        }
        String clean = key.trim();
        if (clean.length() <= 6) {
            return "***";
        }
        return clean.substring(0, 4) + "****" + clean.substring(clean.length() - 2);
    }
}
