package com.throttlix.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.throttlix.auth.ApiKeyAuthService;
import com.throttlix.dao.ApiKeyDAO;
import com.throttlix.dao.ApiKeyDAO.ApiKeySummary;
import com.throttlix.dao.ClientDAO;
import com.throttlix.database.DatabaseConfig;
import com.throttlix.model.ApiKey;
import com.throttlix.model.Client;
import com.throttlix.service.ApiKeyManagementService.GeneratedApiKey;
import com.throttlix.service.ApiKeyManagementService.ResourceNotFoundException;
import com.throttlix.service.ApiKeyManagementService.RevokeResult;
import java.sql.Connection;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class ApiKeyManagementServiceTest {

    private ApiKeyDAO apiKeyDAO;
    private ClientDAO clientDAO;
    private DatabaseConfig databaseConfig;
    private Connection connection;
    private ApiKeyManagementService service;

    @BeforeEach
    void setUp() throws Exception {
        apiKeyDAO = mock(ApiKeyDAO.class);
        clientDAO = mock(ClientDAO.class);
        databaseConfig = mock(DatabaseConfig.class);
        connection = mock(Connection.class);
        when(databaseConfig.getConnection()).thenReturn(connection);
        service = new ApiKeyManagementService(apiKeyDAO, clientDAO, databaseConfig);
    }

    @Test
    void listClientsReturnsRegisteredClients() throws Exception {
        List<Client> expected = List.of(new Client(1L, "client-analytics", true, Instant.now()));
        when(clientDAO.findAllClients(connection)).thenReturn(expected);

        List<Client> actual = service.listClients();
        assertEquals(1, actual.size());
        assertEquals("client-analytics", actual.get(0).name());
    }

    @Test
    void listApiKeysReturnsKeySummaries() throws Exception {
        List<ApiKeySummary> expected = List.of(
                new ApiKeySummary(10L, 1L, "client-analytics", "prod-key", true, Instant.now(), null)
        );
        when(apiKeyDAO.findAllKeys(connection)).thenReturn(expected);

        List<ApiKeySummary> actual = service.listApiKeys();
        assertEquals(1, actual.size());
        assertEquals("prod-key", actual.get(0).name());
        assertTrue(actual.get(0).active());
    }

    @Test
    void generateApiKeyStoresSha256HashAndReturnsUniqueRawKey() throws Exception {
        Client client = new Client(1L, "client-analytics", true, Instant.now());
        when(clientDAO.findClientById(connection, 1L)).thenReturn(Optional.of(client));
        when(apiKeyDAO.createApiKey(eq(connection), eq(1L), eq("ci-key"), anyString())).thenReturn(42L, 43L);

        GeneratedApiKey first = service.generateApiKey(1L, null, "ci-key");
        GeneratedApiKey second = service.generateApiKey(1L, null, "ci-key");

        assertEquals(42L, first.apiKeyId());
        assertNotNull(first.rawKey());
        assertTrue(first.rawKey().startsWith("thx_live_"));
        assertNotEquals(first.rawKey(), second.rawKey());

        ArgumentCaptor<String> hashCaptor = ArgumentCaptor.forClass(String.class);
        verify(apiKeyDAO, org.mockito.Mockito.times(2)).createApiKey(eq(connection), eq(1L), eq("ci-key"), hashCaptor.capture());
        String storedHash = hashCaptor.getAllValues().get(0);
        assertEquals(ApiKeyAuthService.hashKey(first.rawKey()), storedHash);
        assertNotEquals(first.rawKey(), storedHash);
    }

    @Test
    void generateApiKeyValidatesInputsAndMissingClient() throws Exception {
        assertThrows(IllegalArgumentException.class, () -> service.generateApiKey(1L, null, "  "));
        assertThrows(IllegalArgumentException.class, () -> service.generateApiKey(null, null, "key-1"));

        when(clientDAO.findClientById(connection, 999L)).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> service.generateApiKey(999L, null, "key-1"));
    }

    @Test
    void revokeApiKeyUpdatesDatabaseAndHandlesAlreadyRevoked() throws Exception {
        ApiKey activeKey = new ApiKey(7L, 1L, "k1", "hash", true, Instant.now(), null);
        when(apiKeyDAO.findById(connection, 7L)).thenReturn(Optional.of(activeKey));
        when(apiKeyDAO.revokeApiKeyById(connection, 7L)).thenReturn(true);

        RevokeResult res = service.revokeApiKey(7L);
        assertTrue(res.revoked());
        assertEquals(7L, res.apiKeyId());

        ApiKey inactiveKey = new ApiKey(8L, 1L, "k2", "hash2", false, Instant.now(), Instant.now());
        when(apiKeyDAO.findById(connection, 8L)).thenReturn(Optional.of(inactiveKey));
        RevokeResult already = service.revokeApiKey(8L);
        assertFalse(already.revoked());

        when(apiKeyDAO.findById(any(), anyLong())).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> service.revokeApiKey(404L));
    }
}
