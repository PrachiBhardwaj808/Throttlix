package com.throttlix.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ClientConsoleTableTest {

    @Test
    void burstTableRowsStayWithinNarrowTerminalWidth() {
        int terminalWidth = 60;
        int endpointWidth = Math.max(7, Math.min(32, terminalWidth - 50));

        String row = ClientConsole.formatBurstTableRow(
                terminalWidth,
                endpointWidth,
                "12", "GET", "/api/a/very/long/custom/endpoint", "429 Too Many Requests",
                "0/0", "3 s", "1234 ms", "LIMITED");

        assertEquals(terminalWidth, row.length());
        assertTrue(row.contains("~"));
    }

    @Test
    void burstTableRowsKeepAllColumnsAtWideTerminalWidth() {
        int terminalWidth = 120;
        int endpointWidth = Math.max(7, Math.min(32, terminalWidth - 50));

        String row = ClientConsole.formatBurstTableRow(
                terminalWidth,
                endpointWidth,
                "1", "GET", "/api/products", "200 OK", "10/9", "-", "12 ms", "ALLOWED");

        assertEquals(terminalWidth, row.length());
        assertTrue(row.contains("/api/products"));
        assertTrue(row.contains("ALLOWED"));
    }

    @Test
    void remainingCountIsLabeledAsAdditionalRequests() {
        assertEquals("8 requests", ClientConsole.formatRemainingRequests("8"));
        assertEquals("1 request", ClientConsole.formatRemainingRequests("1"));
        assertEquals("0 requests", ClientConsole.formatRemainingRequests("0"));
    }

    @Test
    void missingOrInvalidRemainingCountIsClearlyUnknown() {
        assertTrue(ClientConsole.formatRemainingRequests(null).startsWith("Unknown"));
        assertTrue(ClientConsole.formatRemainingRequests("not-a-number").startsWith("Unknown"));
    }

    @Test
    void burstCountShowsAvailableBeforeAndAfterEachRequest() {
        assertEquals("1/0", ClientConsole.formatNowAndLeft(200, "0"));
        assertEquals("5/4", ClientConsole.formatNowAndLeft(200, "4"));
        assertEquals("0/0", ClientConsole.formatNowAndLeft(429, "0"));
        assertEquals("N/A", ClientConsole.formatNowAndLeft(500, "0"));
        assertEquals("N/A", ClientConsole.formatNowAndLeft(200, "unknown"));
    }
}
