package com.throttlix.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.throttlix.core.AlgorithmType;
import com.throttlix.core.RateLimitPolicy;
import com.throttlix.dao.ClientDAO;
import com.throttlix.dao.RateLimitPolicyDAO;
import com.throttlix.dao.RateLimitPolicyDAO.PolicyView;
import com.throttlix.database.DatabaseConfig;
import com.throttlix.model.Client;
import com.throttlix.service.PolicyManagementService.PolicyInUseException;
import java.sql.Connection;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class PolicyManagementServiceTest {

    private RateLimitPolicyDAO policyDAO;
    private ClientDAO clientDAO;
    private DatabaseConfig databaseConfig;
    private Connection connection;
    private RateLimiterService rateLimiterService;
    private PolicyManagementService service;

    @BeforeEach
    void setUp() throws Exception {
        policyDAO = mock(RateLimitPolicyDAO.class);
        clientDAO = mock(ClientDAO.class);
        databaseConfig = mock(DatabaseConfig.class);
        connection = mock(Connection.class);
        rateLimiterService = mock(RateLimiterService.class);
        when(databaseConfig.getConnection()).thenReturn(connection);
        service = new PolicyManagementService(policyDAO, clientDAO, databaseConfig, rateLimiterService);
    }

    @Test
    void createTokenBucketAndSlidingWindowPolicies() throws Exception {
        PolicyView tbView = new PolicyView(
                10L, "tb-standard", AlgorithmType.TOKEN_BUCKET, 5, 1, 2, 1000L, true, Instant.now(), List.of());
        when(policyDAO.createPolicy(eq(connection), eq("tb-standard"), any(RateLimitPolicy.class))).thenReturn(10L);
        when(policyDAO.findAllPolicies(connection)).thenReturn(List.of(tbView));

        PolicyView created = service.createPolicy("tb-standard", AlgorithmType.TOKEN_BUCKET, 5, null, 2, 1000L, true, null);
        assertEquals(AlgorithmType.TOKEN_BUCKET, created.algorithm());
        assertEquals(5, created.requestLimit());
    }

    @Test
    void updatePolicyEvictsAssignedClientCache() throws Exception {
        RateLimitPolicy existing = RateLimitPolicy.createSlidingWindowPolicy("5", "template", 5, 10000L);
        PolicyView updatedView = new PolicyView(
                5L, "sw-updated", AlgorithmType.SLIDING_WINDOW, 20, 30, null, null, true, Instant.now(), List.of("client-mobile"));

        when(policyDAO.findPolicyById(connection, 5L, "template")).thenReturn(Optional.of(existing));
        when(policyDAO.findAssignedClientNames(connection, 5L)).thenReturn(List.of("client-mobile"));
        when(policyDAO.findAllPolicies(connection)).thenReturn(List.of(updatedView));

        PolicyView result = service.updatePolicy(5L, "sw-updated", AlgorithmType.SLIDING_WINDOW, 20, 30L, null, null, true, null);
        assertEquals(20, result.requestLimit());
        verify(rateLimiterService).evictClientPolicy("client-mobile");
    }

    @Test
    void deleteAssignedPolicyThrowsConflict() throws Exception {
        RateLimitPolicy existing = RateLimitPolicy.createTokenBucketPolicy("3", "template", 5, 1, 1000L);
        when(policyDAO.findPolicyById(connection, 3L, "template")).thenReturn(Optional.of(existing));
        when(policyDAO.isPolicyAssigned(connection, 3L)).thenReturn(true);

        assertThrows(PolicyInUseException.class, () -> service.deletePolicy(3L));
    }

    @Test
    void deleteUnassignedPolicySucceeds() throws Exception {
        RateLimitPolicy existing = RateLimitPolicy.createTokenBucketPolicy("4", "template", 5, 1, 1000L);
        when(policyDAO.findPolicyById(connection, 4L, "template")).thenReturn(Optional.of(existing));
        when(policyDAO.isPolicyAssigned(connection, 4L)).thenReturn(false);

        service.deletePolicy(4L);
        verify(policyDAO).deletePolicyById(connection, 4L);
    }

    @Test
    void assignPolicyEvictsClientCache() throws Exception {
        RateLimitPolicy existing = RateLimitPolicy.createTokenBucketPolicy("2", "template", 5, 1, 1000L);
        Client client = new Client(1L, "client-analytics", true, Instant.now());
        PolicyView view = new PolicyView(2L, "tb", AlgorithmType.TOKEN_BUCKET, 5, 1, 1, 1000L, true, Instant.now(), List.of("client-analytics"));

        when(policyDAO.findPolicyById(connection, 2L, "template")).thenReturn(Optional.of(existing));
        when(clientDAO.findClientById(connection, 1L)).thenReturn(Optional.of(client));
        when(policyDAO.findAllPolicies(connection)).thenReturn(List.of(view));

        service.assignPolicy(2L, 1L);
        verify(policyDAO).assignPolicyToClient(connection, 1L, 2L);
        verify(rateLimiterService).evictClientPolicy("client-analytics");
    }
}
