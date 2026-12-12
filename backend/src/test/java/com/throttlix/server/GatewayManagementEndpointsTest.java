package com.throttlix.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.throttlix.auth.ApiKeyAuthService;
import com.throttlix.core.AlgorithmType;
import com.throttlix.dao.ApiKeyDAO.ApiKeySummary;
import com.throttlix.dao.RateLimitPolicyDAO.PolicyView;
import com.throttlix.dao.RequestLogDAO.AlgorithmStat;
import com.throttlix.dao.RequestLogDAO.ClientStat;
import com.throttlix.dao.RequestLogDAO.DashboardAnalytics;
import com.throttlix.dao.RequestLogDAO.EndpointStat;
import com.throttlix.dao.RequestLogDAO.TimeBucketStat;
import com.throttlix.database.DatabaseConfig;
import com.throttlix.model.Client;
import com.throttlix.model.RequestLog;
import com.throttlix.service.ApiKeyManagementService;
import com.throttlix.service.ApiKeyManagementService.GeneratedApiKey;
import com.throttlix.service.ApiKeyManagementService.ResourceNotFoundException;
import com.throttlix.service.ApiKeyManagementService.RevokeResult;
import com.throttlix.service.PolicyManagementService;
import com.throttlix.service.PolicyManagementService.PolicyInUseException;
import com.throttlix.service.RateLimiterService;
import com.throttlix.service.RequestLogService;
import com.throttlix.service.RequestLogService.PagedLogsResult;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class GatewayManagementEndpointsTest {

    private ApiKeyManagementService managementService;
    private PolicyManagementService policyService;
    private RequestLogService logService;
    private GatewayServer server;
    private HttpClient httpClient;
    private String baseUrl;

    @BeforeEach
    void setUp() throws Exception {
        managementService = mock(ApiKeyManagementService.class);
        policyService = mock(PolicyManagementService.class);
        logService = mock(RequestLogService.class);
        server = new GatewayServer(
                0,
                new ApiKeyAuthService(),
                new RateLimiterService(),
                managementService,
                policyService,
                logService,
                new DatabaseConfig(),
                false
        );
        server.start();
        baseUrl = "http://localhost:" + server.getPort();
        httpClient = HttpClient.newHttpClient();
    }

    @AfterEach
    void tearDown() {
        if (server != null) {
            server.stop(0);
        }
    }

    @Test
    void shouldListClientsAndApiKeys() throws Exception {
        when(managementService.listClients()).thenReturn(
                List.of(new Client(1L, "client-analytics", true, Instant.parse("2026-01-01T00:00:00Z")))
        );
        when(managementService.listApiKeys()).thenReturn(
                List.of(new ApiKeySummary(5L, 1L, "client-analytics", "key-a", true, Instant.parse("2026-01-01T00:00:00Z"), null))
        );

        HttpResponse<String> clientsResp = httpClient.send(
                HttpRequest.newBuilder().uri(URI.create(baseUrl + "/api/clients")).GET().build(),
                HttpResponse.BodyHandlers.ofString()
        );
        assertEquals(200, clientsResp.statusCode());
        assertTrue(clientsResp.body().contains("client-analytics"));

        HttpResponse<String> keysResp = httpClient.send(
                HttpRequest.newBuilder().uri(URI.create(baseUrl + "/api/keys")).GET().build(),
                HttpResponse.BodyHandlers.ofString()
        );
        assertEquals(200, keysResp.statusCode());
        assertTrue(keysResp.body().contains("key-a"));
        assertFalse(keysResp.body().contains("keyHash"));
    }

    @Test
    void shouldGenerateAndRevokeApiKeyOverHttp() throws Exception {
        when(managementService.generateApiKey(1L, null, "ci-key")).thenReturn(
                new GeneratedApiKey(12L, 1L, "client-analytics", "ci-key", "thx_live_secret123", true, Instant.parse("2026-01-01T00:00:00Z"))
        );
        when(managementService.revokeApiKey(12L)).thenReturn(
                new RevokeResult(12L, true, "API key revoked successfully")
        );
        when(managementService.revokeApiKey(999L)).thenThrow(new ResourceNotFoundException("API key not found: 999"));

        HttpResponse<String> createResp = httpClient.send(
                HttpRequest.newBuilder()
                        .uri(URI.create(baseUrl + "/api/keys"))
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString("{\"clientId\":1,\"name\":\"ci-key\"}"))
                        .build(),
                HttpResponse.BodyHandlers.ofString()
        );
        assertEquals(201, createResp.statusCode());
        assertTrue(createResp.body().contains("thx_live_secret123"));

        HttpResponse<String> deleteResp = httpClient.send(
                HttpRequest.newBuilder().uri(URI.create(baseUrl + "/api/keys/12")).DELETE().build(),
                HttpResponse.BodyHandlers.ofString()
        );
        assertEquals(200, deleteResp.statusCode());
        assertTrue(deleteResp.body().contains("\"revoked\":true"));

        HttpResponse<String> missingDelete = httpClient.send(
                HttpRequest.newBuilder().uri(URI.create(baseUrl + "/api/keys/999")).DELETE().build(),
                HttpResponse.BodyHandlers.ofString()
        );
        assertEquals(404, missingDelete.statusCode());
    }

    @Test
    void shouldSupportPolicyCrudOverHttp() throws Exception {
        PolicyView tbPolicy = new PolicyView(
                10L, "tb-tier", AlgorithmType.TOKEN_BUCKET, 5, 1, 1, 1000L, true, Instant.parse("2026-01-01T00:00:00Z"), List.of());
        when(policyService.listPolicies()).thenReturn(List.of(tbPolicy));
        when(policyService.createPolicy("tb-tier", AlgorithmType.TOKEN_BUCKET, 5, null, 1, 1000L, true, null))
                .thenReturn(tbPolicy);
        when(policyService.updatePolicy(10L, "tb-tier", AlgorithmType.TOKEN_BUCKET, 10, null, 2, 1000L, true, null))
                .thenReturn(new PolicyView(10L, "tb-tier", AlgorithmType.TOKEN_BUCKET, 10, 1, 2, 1000L, true, Instant.parse("2026-01-01T00:00:00Z"), List.of()));
        org.mockito.Mockito.doThrow(new PolicyInUseException("Assigned")).when(policyService).deletePolicy(10L);

        HttpResponse<String> listResp = httpClient.send(
                HttpRequest.newBuilder().uri(URI.create(baseUrl + "/api/policies")).GET().build(),
                HttpResponse.BodyHandlers.ofString()
        );
        assertEquals(200, listResp.statusCode());
        assertTrue(listResp.body().contains("tb-tier"));

        HttpResponse<String> createResp = httpClient.send(
                HttpRequest.newBuilder()
                        .uri(URI.create(baseUrl + "/api/policies"))
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(
                                "{\"name\":\"tb-tier\",\"algorithm\":\"TOKEN_BUCKET\",\"requestLimit\":5,\"refillTokens\":1,\"refillDurationMillis\":1000,\"enabled\":true}"))
                        .build(),
                HttpResponse.BodyHandlers.ofString()
        );
        assertEquals(201, createResp.statusCode());

        HttpResponse<String> updateResp = httpClient.send(
                HttpRequest.newBuilder()
                        .uri(URI.create(baseUrl + "/api/policies/10"))
                        .header("Content-Type", "application/json")
                        .PUT(HttpRequest.BodyPublishers.ofString(
                                "{\"name\":\"tb-tier\",\"algorithm\":\"TOKEN_BUCKET\",\"requestLimit\":10,\"refillTokens\":2,\"refillDurationMillis\":1000,\"enabled\":true}"))
                        .build(),
                HttpResponse.BodyHandlers.ofString()
        );
        assertEquals(200, updateResp.statusCode());
        assertTrue(updateResp.body().contains("\"requestLimit\":10"));

        HttpResponse<String> conflictDelete = httpClient.send(
                HttpRequest.newBuilder().uri(URI.create(baseUrl + "/api/policies/10")).DELETE().build(),
                HttpResponse.BodyHandlers.ofString()
        );
        assertEquals(409, conflictDelete.statusCode());
    }

    @Test
    void shouldReturnLogsAndAnalyticsOverHttp() throws Exception {
        RequestLog logEntry = new RequestLog(
                1L, "REQ-1001", 1L, "client-analytics", 2L, "prod-key", "/api/limit", "GET", 200,
                "TOKEN_BUCKET", true, 12, Instant.parse("2026-01-01T00:00:00Z")
        );
        when(logService.getLogs(null, "ALL", "ALL", null, 1, 10))
                .thenReturn(new PagedLogsResult(List.of(logEntry), 1L, 1, 10));
        when(logService.getDashboardAnalytics()).thenReturn(new DashboardAnalytics(
                10L, 8L, 2L, 3L,
                List.of(new AlgorithmStat("TOKEN_BUCKET", 10L, 8L, 2L)),
                List.of(new EndpointStat("/api/limit", 10L, 8L, 2L)),
                List.of(new ClientStat("client-analytics", 10L, 8L, 2L)),
                List.of(new TimeBucketStat("09:00:00", 10L, 8L, 2L, 11L))
        ));

        HttpResponse<String> logsResp = httpClient.send(
                HttpRequest.newBuilder().uri(URI.create(baseUrl + "/api/logs?status=ALL&endpoint=ALL&page=1&pageSize=10")).GET().build(),
                HttpResponse.BodyHandlers.ofString()
        );
        assertEquals(200, logsResp.statusCode());
        assertTrue(logsResp.body().contains("REQ-1001"));

        HttpResponse<String> analyticsResp = httpClient.send(
                HttpRequest.newBuilder().uri(URI.create(baseUrl + "/api/analytics")).GET().build(),
                HttpResponse.BodyHandlers.ofString()
        );
        assertEquals(200, analyticsResp.statusCode());
        assertTrue(analyticsResp.body().contains("\"totalRequests\":10"));
        assertTrue(analyticsResp.body().contains("\"blockedRequests\":2"));
    }
}
