package com.throttlix.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.throttlix.auth.ApiKeyAuthService;
import com.throttlix.database.DatabaseConfig;
import com.throttlix.service.RateLimiterService;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class DemoPolicyConfigurationTest {

    private GatewayServer server;
    private HttpClient client;
    private String baseUrl;

    @BeforeEach
    void setUp() throws Exception {
        server = new GatewayServer(0, new ApiKeyAuthService(), new RateLimiterService(), new DatabaseConfig(), false);
        server.start();
        baseUrl = "http://localhost:" + server.getPort();
        client = HttpClient.newHttpClient();
    }

    @AfterEach
    void tearDown() {
        if (server != null) {
            server.stop(0);
        }
    }

    @Test
    void slidingWindowSettingsApplyToLiveRequestsAndRecoverAfterWindow() throws Exception {
        HttpResponse<String> configured = configurePolicy(
                "thx-test-key-2", "{\"requestLimit\":2,\"windowSeconds\":1}");
        assertEquals(200, configured.statusCode());
        assertTrue(configured.body().contains("\"windowSeconds\":1"));
        HttpResponse<String> currentSettings = getPolicySettings("thx-test-key-2");
        assertEquals(200, currentSettings.statusCode());
        assertTrue(currentSettings.body().contains("\"requestLimit\":2"));
        assertTrue(currentSettings.body().contains("\"windowSeconds\":1"));

        assertEquals("1", sendRequest("thx-test-key-2").headers()
                .firstValue("X-RateLimit-Remaining").orElse(null));
        assertEquals("0", sendRequest("thx-test-key-2").headers()
                .firstValue("X-RateLimit-Remaining").orElse(null));
        assertEquals(429, sendRequest("thx-test-key-2").statusCode());

        Thread.sleep(1_100);
        HttpResponse<String> afterWindow = sendRequest("thx-test-key-2");
        assertEquals(200, afterWindow.statusCode());
        assertEquals("1", afterWindow.headers().firstValue("X-RateLimit-Remaining").orElse(null));
    }

    @Test
    void tokenBucketSettingsApplyToLiveRequestsAndRefill() throws Exception {
        HttpResponse<String> configured = configurePolicy(
                "thx-test-key-1", "{\"capacity\":2,\"refillTokens\":1,\"refillIntervalSeconds\":1}");
        assertEquals(200, configured.statusCode());
        assertTrue(configured.body().contains("\"refillIntervalSeconds\":1"));

        assertEquals("1", sendRequest("thx-test-key-1").headers()
                .firstValue("X-RateLimit-Remaining").orElse(null));
        assertEquals("0", sendRequest("thx-test-key-1").headers()
                .firstValue("X-RateLimit-Remaining").orElse(null));
        assertEquals(429, sendRequest("thx-test-key-1").statusCode());

        Thread.sleep(1_100);
        HttpResponse<String> afterRefill = sendRequest("thx-test-key-1");
        assertEquals(200, afterRefill.statusCode());
        assertEquals("0", afterRefill.headers().firstValue("X-RateLimit-Remaining").orElse(null));
    }

    @Test
    void policyConfigurationRequiresAValidDemoKey() throws Exception {
        HttpResponse<String> response = configurePolicy("invalid-key", "{\"windowSeconds\":5}");

        assertEquals(401, response.statusCode());
    }

    @Test
    void policyConfigurationRejectsNonPositiveDurations() throws Exception {
        HttpResponse<String> response = configurePolicy(
                "thx-test-key-2", "{\"requestLimit\":2,\"windowSeconds\":0}");

        assertEquals(400, response.statusCode());
    }

    private HttpResponse<String> getPolicySettings(String apiKey) throws Exception {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl + "/api/demo/policy"))
                .header("X-API-Key", apiKey)
                .GET()
                .build();
        return client.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> configurePolicy(String apiKey, String body) throws Exception {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl + "/api/demo/policy"))
                .header("X-API-Key", apiKey)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        return client.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> sendRequest(String apiKey) throws Exception {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl + "/api/products"))
                .header("X-API-Key", apiKey)
                .GET()
                .build();
        return client.send(request, HttpResponse.BodyHandlers.ofString());
    }
}
