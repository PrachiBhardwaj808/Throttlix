package com.throttlix.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.throttlix.auth.ApiKeyAuthService;
import com.throttlix.dao.ApiKeyDAO.ApiKeySummary;
import com.throttlix.database.DatabaseConfig;
import com.throttlix.model.Client;
import com.throttlix.service.ApiKeyManagementService;
import com.throttlix.service.ApiKeyManagementService.GeneratedApiKey;
import com.throttlix.service.ApiKeyManagementService.ResourceNotFoundException;
import com.throttlix.service.ApiKeyManagementService.RevokeResult;
import com.throttlix.service.RateLimiterService;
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
    private GatewayServer server;
    private HttpClient httpClient;
    private String baseUrl;

    @BeforeEach
    void setUp() throws Exception {
        managementService = mock(ApiKeyManagementService.class);
        server = new GatewayServer(
                0,
                new ApiKeyAuthService(),
                new RateLimiterService(),
                managementService,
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
}
