package com.throttlix.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ClientConsoleTableTest {

    @Test
    void burstTableRowsStayWithinNarrowTerminalWidth() {
        int terminalWidth = 60;
        int endpointWidth = Math.max(8, Math.min(32, terminalWidth - 49));

        String row = ClientConsole.formatBurstTableRow(
                terminalWidth,
                endpointWidth,
                "12", "GET", "/api/a/very/long/custom/endpoint", "429 Too Many Requests",
                "0", "3 s", "1234 ms", "LIMITED");

        assertEquals(terminalWidth, row.length());
        assertTrue(row.contains("~"));
    }

    @Test
    void burstTableRowsKeepAllColumnsAtWideTerminalWidth() {
        int terminalWidth = 120;
        int endpointWidth = Math.max(8, Math.min(32, terminalWidth - 49));

        String row = ClientConsole.formatBurstTableRow(
                terminalWidth,
                endpointWidth,
                "1", "GET", "/api/products", "200 OK", "9", "-", "12 ms", "ALLOWED");

        assertEquals(terminalWidth, row.length());
        assertTrue(row.contains("/api/products"));
        assertTrue(row.contains("ALLOWED"));
    }
}
