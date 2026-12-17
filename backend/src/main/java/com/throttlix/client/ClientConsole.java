package com.throttlix.client;

import java.io.Console;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Scanner;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Terminal 2: Throttlix Interactive Client Console.
 * Sends real HTTP requests to the Throttlix Gateway Server using Java 21 HttpClient.
 * Demonstrates the full client-side request lifecycle, authentication header propagation,
 * rate-limiting header inspection, and burst traffic evaluation.
 */
public class ClientConsole {

    private static final int DEFAULT_TABLE_WIDTH = 100;
    private static final int MIN_TABLE_WIDTH = 57;

    // ANSI colors disabled for clean terminal output
    private static final String RESET = "";
    private static final String CYAN = "";
    private static final String GREEN = "";
    private static final String RED = "";
    private static final String YELLOW = "";
    private static final String BOLD = "";
    private static final String DIM = "";

    public static final String DEFAULT_SERVER_URL = "http://localhost:8080";
    public static final String DEFAULT_ENDPOINT = "/api/products";
    public static final String DEFAULT_METHOD = "GET";

    private final HttpClient httpClient;
    private final Scanner scanner;
    private String serverUrl = DEFAULT_SERVER_URL;
    private String apiKey = null;
    private String endpoint = DEFAULT_ENDPOINT;
    private String httpMethod = DEFAULT_METHOD;
    private int tokenBucketCapacity = 10;
    private int tokenBucketRefillTokens = 5;
    private long tokenBucketRefillIntervalSeconds = 1;
    private int slidingWindowRequestLimit = 5;
    private long slidingWindowDurationSeconds = 10;
    private boolean tokenBucketSettingsLoaded;
    private boolean slidingWindowSettingsLoaded;

    public ClientConsole() {
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .build();
        this.scanner = new Scanner(System.in);
    }

    public static void main(String[] args) {
        ClientConsole client = new ClientConsole();
        if (args.length > 0 && args[0] != null && !args[0].isBlank()) {
            client.serverUrl = args[0].trim();
        }
        client.runInteractiveLoop();
    }

    public void runInteractiveLoop() {
        boolean running = true;

        while (running) {
            printMainMenu();
            System.out.print(CYAN + BOLD + "Select Option (1-9): " + RESET);
            String input = scanner.nextLine().trim();

            switch (input) {
                case "1" -> sendSingleRequest();
                case "2" -> sendMultipleRequests();
                case "3" -> configureApiKey();
                case "4" -> changeEndpointAndMethod();
                case "5" -> viewConfiguration();
                case "6" -> selectDemoApiKey();
                case "7" -> changeServerUrl();
                case "8" -> configureDemoRateLimit();
                case "9", "exit", "quit" -> {
                    System.out.println(CYAN + "\nExiting Throttlix API Client. Goodbye!" + RESET);
                    running = false;
                }
                default -> System.out.println(RED + "Invalid option. Please choose between 1 and 9." + RESET);
            }
        }
    }

    private void printMainMenu() {
        int width = terminalWidth();
        String divider = "=".repeat(width);
        System.out.println();
        System.out.println(CYAN + BOLD + divider + RESET);
        printWrapped("THROTTLIX API CLIENT");
        printWrapped("Intelligent API Traffic Manager");
        System.out.println(CYAN + BOLD + divider + RESET);
        printWrapped("  Target Server   : " + serverUrl);
        printWrapped("  Active Endpoint : " + endpoint + " [" + httpMethod + "]");
        printWrapped("  Active API Key  : " + (apiKey != null ? maskApiKey(apiKey) : "[NOT CONFIGURED]"));
        if ("thx-test-key-1".equals(apiKey) && tokenBucketSettingsLoaded) {
            printWrapped("  Rate Limit      : " + tokenBucketCapacity + " tokens; refill "
                    + tokenBucketRefillTokens + " / " + tokenBucketRefillIntervalSeconds + " sec");
        } else if ("thx-test-key-2".equals(apiKey) && slidingWindowSettingsLoaded) {
            printWrapped("  Rate Limit      : " + slidingWindowRequestLimit + " requests / "
                    + slidingWindowDurationSeconds + " sec");
        }
        System.out.println(CYAN + "-".repeat(width) + RESET);
        printWrapped("  1. Send API Request");
        printWrapped("  2. Send Multiple Requests (Traffic Burst Simulation)");
        printWrapped("  3. Configure API Key (Secure Input)");
        printWrapped("  4. Change API Endpoint / HTTP Method");
        printWrapped("  5. View Request Configuration");
        printWrapped("  6. Quick Select Demo Keys (Token Bucket / Sliding Window / Invalid)");
        printWrapped("  7. Change Target Server URL");
        printWrapped("  8. Configure Demo Rate Limit");
        printWrapped("  9. Exit");
        System.out.println(CYAN + divider + RESET);
    }

    private void sendSingleRequest() {
        if (apiKey == null || apiKey.isBlank()) {
            System.out.println(YELLOW + "\n[WARNING] No API key is currently configured." + RESET);
            System.out.print("Send request without API key to test 401 Unauthorized? (y/n): ");
            String ans = scanner.nextLine().trim();
            if (!ans.equalsIgnoreCase("y")) {
                configureApiKey();
                if (apiKey == null || apiKey.isBlank()) {
                    return;
                }
            }
        }

        System.out.println();
        System.out.println(CYAN + "[DISPATCHING REQUEST] -> " + httpMethod + " " + serverUrl + endpoint + RESET);

        long startTime = System.currentTimeMillis();
        try {
            HttpRequest request = buildHttpRequest();
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            long latency = System.currentTimeMillis() - startTime;

            displaySingleResponse(response, latency);
        } catch (IOException | InterruptedException e) {
            System.out.println(RED + "\n[CONNECTION FAILED] Unable to reach Gateway Server at " + serverUrl + RESET);
            System.out.println(RED + "Error details: " + e.getMessage() + RESET);
            System.out.println(YELLOW + "Make sure Terminal 1 (ServerConsole) is running." + RESET);
            if (e instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
        }
    }

    private void sendMultipleRequests() {
        if (apiKey == null || apiKey.isBlank()) {
            System.out.println(YELLOW + "\n[WARNING] No API key is configured. Please select or enter a key first." + RESET);
            selectDemoApiKey();
            if (apiKey == null) {
                return;
            }
        }

        System.out.print("\nRequests to send (e.g. 5): ");
        int totalRequests;
        try {
            totalRequests = Integer.parseInt(scanner.nextLine().trim());
            if (totalRequests <= 0) {
                System.out.println(RED + "Number of requests must be positive." + RESET);
                return;
            }
        } catch (NumberFormatException e) {
            System.out.println(RED + "Invalid number format." + RESET);
            return;
        }

        System.out.print("Delay in ms (0 for burst): ");
        long delayMs = 0;
        try {
            String delayInput = scanner.nextLine().trim();
            if (!delayInput.isEmpty()) {
                delayMs = Long.parseLong(delayInput);
            }
        } catch (NumberFormatException e) {
            System.out.println(YELLOW + "Invalid delay format, defaulting to 0 ms." + RESET);
            delayMs = 0;
        }

        int tableWidth = terminalWidth();
        int endpointWidth = Math.max(7, Math.min(32, tableWidth - 50));
        String divider = "-".repeat(tableWidth);

        System.out.println();
        System.out.println(divider);
        System.out.println("EXECUTING BURST TRAFFIC SIMULATION");
        System.out.println(divider);
        printWrapped("Target Endpoint : " + httpMethod + " " + serverUrl + endpoint);
        System.out.println("Total Requests  : " + totalRequests);
        System.out.println("Inter-Delay     : " + delayMs + " ms");
        System.out.println("API Key Used    : " + maskApiKey(apiKey));
        printWrapped("NOW/LEFT = whole request slots available before this attempt / after it; N/A = count unavailable");
        System.out.println(divider);
        System.out.println(formatBurstTableRow(tableWidth, endpointWidth,
                "#", "METHOD", "ENDPOINT", "HTTP", "NOW/LEFT", "RETRY", "LATENCY", "DECISION"));
        System.out.println(divider);

        int allowedCount = 0;
        int rateLimitedCount = 0;
        int errorCount = 0;
        long totalLatency = 0;

        for (int i = 1; i <= totalRequests; i++) {
            long reqStart = System.currentTimeMillis();
            try {
                HttpRequest request = buildHttpRequest();
                HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
                long latency = System.currentTimeMillis() - reqStart;
                totalLatency += latency;

                int statusCode = response.statusCode();
                String remainingHeader = response.headers().firstValue("X-RateLimit-Remaining").orElse("N/A");
                String retryAfterHeader = response.headers().firstValue("Retry-After").orElse("-");

                String statusColor;
                String decision;

                if (statusCode == 200) {
                    statusColor = GREEN;
                    decision = "ALLOWED";
                    allowedCount++;
                } else if (statusCode == 429) {
                    statusColor = YELLOW;
                    decision = "LIMITED";
                    rateLimitedCount++;
                } else {
                    statusColor = RED;
                    decision = "REJECTED (" + statusCode + ")";
                    errorCount++;
                }

                System.out.println(formatBurstTableRow(tableWidth, endpointWidth,
                        String.valueOf(i), httpMethod, endpoint,
                        "HTTP " + statusCode, formatNowAndLeft(statusCode, remainingHeader),
                        (retryAfterHeader.equals("-") ? "-" : retryAfterHeader + " s"),
                        latency + " ms", decision));

                if (delayMs > 0 && i < totalRequests) {
                    Thread.sleep(delayMs);
                }
            } catch (IOException | InterruptedException e) {
                System.out.println(formatBurstTableRow(tableWidth, endpointWidth,
                        String.valueOf(i), httpMethod, endpoint, "ERROR", "N/A", "-", "-", "FAILED"));
                errorCount++;
                if (e instanceof InterruptedException) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        }

        System.out.println(divider);
        System.out.println("[BURST EXECUTION SUMMARY]");
        System.out.println("  Total Requests Sent : " + totalRequests);
        System.out.println("  Allowed (200 OK)    : " + GREEN + allowedCount + RESET);
        System.out.println("  Rate Limited (429)  : " + YELLOW + rateLimitedCount + RESET);
        System.out.println("  Other / Errors      : " + (errorCount > 0 ? RED + errorCount + RESET : "0"));
        if (totalRequests > 0) {
            double avgLatency = (double) totalLatency / totalRequests;
            System.out.printf("  Average Latency     : %.1f ms%n", avgLatency);
        }
        System.out.println(divider);
    }

    static int terminalWidth() {
        String configuredWidth = System.getenv("COLUMNS");
        if (configuredWidth != null) {
            try {
                return Math.max(MIN_TABLE_WIDTH, Integer.parseInt(configuredWidth.trim()));
            } catch (NumberFormatException ignored) {
                // Use a common terminal width when COLUMNS is unavailable or invalid.
            }
        }
        return DEFAULT_TABLE_WIDTH;
    }

    private static void printWrapped(String text) {
        int width = terminalWidth();
        String remaining = text;
        while (remaining.length() > width) {
            int breakAt = remaining.lastIndexOf(' ', width);
            if (breakAt <= 0) {
                System.out.println(remaining.substring(0, width - 1) + "~");
                return;
            }
            System.out.println(remaining.substring(0, breakAt));
            remaining = "  " + remaining.substring(breakAt).stripLeading();
        }
        System.out.println(remaining);
    }

    static String formatBurstTableRow(int tableWidth, int endpointWidth, String... values) {
        int[] widths = {2, 6, endpointWidth, 10, 8, 5, 7, 8};
        StringBuilder row = new StringBuilder();
        for (int i = 0; i < widths.length; i++) {
            if (i > 0) {
                row.append(' ');
            }
            row.append(padOrClip(values[i], widths[i]));
        }
        return padOrClip(row.toString(), tableWidth);
    }

    static String formatNowAndLeft(int statusCode, String remainingHeader) {
        if (statusCode == 429) {
            return "0/0";
        }
        if (statusCode != 200 || remainingHeader == null || remainingHeader.isBlank()) {
            return "N/A";
        }
        try {
            long left = Long.parseLong(remainingHeader.trim());
            if (left < 0 || left == Long.MAX_VALUE) {
                return "N/A";
            }
            return (left + 1) + "/" + left;
        } catch (NumberFormatException ignored) {
            return "N/A";
        }
    }

    static String formatRemainingRequests(String remainingHeader) {
        if (remainingHeader == null || remainingHeader.isBlank()) {
            return "Unknown (no rate-limit count provided)";
        }
        try {
            long remaining = Long.parseLong(remainingHeader.trim());
            return remaining + (remaining == 1 ? " request" : " requests");
        } catch (NumberFormatException ignored) {
            return "Unknown (invalid rate-limit count)";
        }
    }

    private static String padOrClip(String value, int width) {
        String safeValue = value == null ? "" : value;
        if (safeValue.length() > width) {
            if (width <= 1) {
                return safeValue.substring(0, width);
            }
            return safeValue.substring(0, width - 1) + "~";
        }
        return safeValue + " ".repeat(width - safeValue.length());
    }

    private void displaySingleResponse(HttpResponse<String> response, long latency) {
        int status = response.statusCode();
        String statusColor = status == 200 ? GREEN : (status == 429 ? YELLOW : RED);

        String limitHeader = response.headers().firstValue("X-RateLimit-Limit").orElse("-");
        String remainingHeader = response.headers().firstValue("X-RateLimit-Remaining").orElse(null);
        String retryAfterHeader = response.headers().firstValue("Retry-After").orElse("-");

        System.out.println();
        System.out.println(CYAN + "--------------------------------------------------------------------------------" + RESET);
        System.out.println(BOLD + "[GATEWAY HTTP RESPONSE]" + RESET);
        System.out.println("  Status Code      : " + statusColor + BOLD + status + " " + getReasonPhrase(status) + RESET);
        System.out.println("  Endpoint         : " + endpoint);
        System.out.println("  Response Time    : " + latency + " ms");
        System.out.println("  RateLimit-Limit  : " + limitHeader);
        printWrapped("  Requests Remaining: " + formatRemainingRequests(remainingHeader));
        System.out.println("  Retry-After      : " + (retryAfterHeader.equals("-") ? "-" : retryAfterHeader + " seconds"));
        System.out.println();
        System.out.println(BOLD + "  Response Body:" + RESET);
        System.out.println(prettyPrintJson(response.body(), "    "));
        System.out.println(CYAN + "--------------------------------------------------------------------------------" + RESET);
    }

    private static String prettyPrintJson(String json, String indentPrefix) {
        if (json == null || json.isBlank()) {
            return indentPrefix + "{}";
        }
        StringBuilder sb = new StringBuilder();
        int indentLevel = 0;
        boolean inQuotes = false;
        boolean escape = false;

        sb.append(indentPrefix);

        for (int i = 0; i < json.length(); i++) {
            char c = json.charAt(i);

            if (escape) {
                sb.append(c);
                escape = false;
                continue;
            }

            if (c == '\\') {
                sb.append(c);
                escape = true;
                continue;
            }

            if (c == '"') {
                inQuotes = !inQuotes;
                sb.append(c);
                continue;
            }

            if (inQuotes) {
                sb.append(c);
                continue;
            }

            switch (c) {
                case '{', '[' -> {
                    sb.append(c).append("\n");
                    indentLevel++;
                    appendIndent(sb, indentPrefix, indentLevel);
                }
                case '}', ']' -> {
                    sb.append("\n");
                    indentLevel = Math.max(0, indentLevel - 1);
                    appendIndent(sb, indentPrefix, indentLevel);
                    sb.append(c);
                }
                case ',' -> {
                    sb.append(c).append("\n");
                    appendIndent(sb, indentPrefix, indentLevel);
                }
                case ':' -> sb.append(": ");
                default -> {
                    if (!Character.isWhitespace(c)) {
                        sb.append(c);
                    }
                }
            }
        }
        return sb.toString();
    }

    private static void appendIndent(StringBuilder sb, String prefix, int level) {
        sb.append(prefix);
        sb.append("  ".repeat(Math.max(0, level)));
    }

    private void configureApiKey() {
        System.out.println();
        System.out.println(CYAN + "[SECURE API KEY INPUT]" + RESET);
        System.out.print("Enter API Key: ");

        Console console = System.console();
        String key;
        if (console != null) {
            char[] secret = console.readPassword();
            key = new String(secret).trim();
        } else {
            key = scanner.nextLine().trim();
        }

        if (key.isEmpty()) {
            System.out.println(YELLOW + "API key cleared." + RESET);
            this.apiKey = null;
        } else {
            this.apiKey = key;
            System.out.println(GREEN + "API key accepted: " + maskApiKey(this.apiKey) + RESET);
            System.out.println(DIM + "(Raw API key is masked and will be transmitted via X-API-Key header)" + RESET);
        }
    }

    private void selectDemoApiKey() {
        System.out.println();
        printWrapped("[QUICK DEMO API KEYS]");
        printWrapped("  1. Token Bucket Client   : thx-test-key-1 (Capacity: 10 tokens, Refill: 5/sec)");
        printWrapped("  2. Sliding Window Client : thx-test-key-2 (Limit: 5 requests / 10 sec)");
        printWrapped("  3. Invalid Key Test      : thx-invalid-key-xyz (Tests 401 Unauthorized)");
        printWrapped("  4. Custom Key Entry      : Type your own key");
        System.out.print("Select key (1-4): ");

        String choice = scanner.nextLine().trim();
        System.out.println();
        switch (choice) {
            case "1" -> {
                this.apiKey = "thx-test-key-1";
                System.out.println(GREEN + "Active demo key: thx-test-key-1 (Token Bucket)" + RESET);
            }
            case "2" -> {
                this.apiKey = "thx-test-key-2";
                System.out.println(GREEN + "Active demo key: thx-test-key-2 (Sliding Window)" + RESET);
            }
            case "3" -> {
                this.apiKey = "thx-invalid-key-xyz";
                System.out.println(YELLOW + "Active demo key: thx-invalid-key-xyz (invalid)" + RESET);
            }
            case "4" -> configureApiKey();
            default -> System.out.println(RED + "Invalid choice. Key unchanged." + RESET);
        }
    }

    private void changeEndpointAndMethod() {
        System.out.println();
        System.out.println(CYAN + BOLD + "[ENDPOINT CONFIGURATION]" + RESET);
        System.out.println("  1. /api/products  (Protected Business API)");
        System.out.println("  2. /api/users     (Protected Business API)");
        System.out.println("  3. /api/limit     (Direct Rate Limiting Telemetry)");
        System.out.println("  4. /api/health    (Public Gateway Health Check)");
        System.out.println("  5. Custom Endpoint");
        System.out.print("Choose endpoint (1-5): ");

        String choice = scanner.nextLine().trim();
        switch (choice) {
            case "1" -> this.endpoint = "/api/products";
            case "2" -> this.endpoint = "/api/users";
            case "3" -> this.endpoint = "/api/limit";
            case "4" -> this.endpoint = "/api/health";
            case "5" -> {
                System.out.print("Enter custom URI path (e.g. /api/orders): ");
                String custom = scanner.nextLine().trim();
                if (!custom.startsWith("/")) {
                    custom = "/" + custom;
                }
                this.endpoint = custom;
            }
            default -> System.out.println(YELLOW + "Invalid choice, keeping " + this.endpoint + RESET);
        }

        System.out.print("Select HTTP Method (1. GET, 2. POST) [current: " + httpMethod + "]: ");
        String mChoice = scanner.nextLine().trim();
        if ("2".equals(mChoice) || "POST".equalsIgnoreCase(mChoice)) {
            this.httpMethod = "POST";
        } else if ("1".equals(mChoice) || "GET".equalsIgnoreCase(mChoice)) {
            this.httpMethod = "GET";
        }

        System.out.println(GREEN + "Endpoint updated to: " + httpMethod + " " + endpoint + RESET);
    }

    private void viewConfiguration() {
        System.out.println();
        System.out.println(CYAN + BOLD + "================================================================================" + RESET);
        System.out.println(CYAN + BOLD + "                       CURRENT REQUEST CONFIGURATION                            " + RESET);
        System.out.println(CYAN + BOLD + "================================================================================" + RESET);
        System.out.println("  Target Server   : " + serverUrl);
        System.out.println("  Endpoint Path   : " + endpoint);
        System.out.println("  HTTP Method     : " + httpMethod);
        System.out.println("  Header Sent     : X-API-Key: " + (apiKey != null ? maskApiKey(apiKey) : "[None]"));
        System.out.println("  Full Target URL : " + serverUrl + endpoint);
        System.out.println(CYAN + "================================================================================" + RESET);
    }

    private void changeServerUrl() {
        System.out.print("\nEnter new Gateway Server URL (e.g. http://localhost:8080): ");
        String url = scanner.nextLine().trim();
        if (!url.isEmpty()) {
            if (!url.startsWith("http://") && !url.startsWith("https://")) {
                url = "http://" + url;
            }
            this.serverUrl = url;
            System.out.println(GREEN + "Target Server URL updated to: " + serverUrl + RESET);
        }
    }

    private void configureDemoRateLimit() {
        if (!isDemoApiKey(apiKey)) {
            System.out.println("Select a demo API key first to configure its runtime rate limit.");
            selectDemoApiKey();
        }
        if (!isDemoApiKey(apiKey)) {
            System.out.println("Rate limit configuration is available for the two demo API keys only.");
            return;
        }
        if (!loadCurrentDemoPolicy()) {
            return;
        }

        boolean tokenBucket = "thx-test-key-1".equals(apiKey);
        int requestLimit;
        Integer refillTokens = null;
        Long durationSeconds;

        System.out.println("  1. Configure custom rate limit");
        System.out.println("  2. Reset to default");
        System.out.print("Select an option [1]: ");
        String mode = scanner.nextLine().trim();
        if ("2".equals(mode)) {
            if (tokenBucket) {
                requestLimit = 10;
                refillTokens = 5;
                durationSeconds = 1L;
            } else {
                requestLimit = 5;
                durationSeconds = 10L;
            }
        } else if (tokenBucket) {
            Integer capacity = readPositiveInt("Bucket capacity in requests", tokenBucketCapacity);
            if (capacity == null) return;
            refillTokens = readPositiveInt("Tokens added per refill", tokenBucketRefillTokens);
            if (refillTokens == null) return;
            durationSeconds = readPositiveLong("Refill interval in seconds", tokenBucketRefillIntervalSeconds);
            if (durationSeconds == null) return;
            requestLimit = capacity;
        } else {
            Integer limit = readPositiveInt("Maximum requests in the window", slidingWindowRequestLimit);
            if (limit == null) return;
            durationSeconds = readPositiveLong("Sliding window duration in seconds", slidingWindowDurationSeconds);
            if (durationSeconds == null) return;
            requestLimit = limit;
        }

        String body = tokenBucket
                ? "{\"capacity\":" + requestLimit + ",\"refillTokens\":" + refillTokens
                        + ",\"refillIntervalSeconds\":" + durationSeconds + "}"
                : "{\"requestLimit\":" + requestLimit + ",\"windowSeconds\":" + durationSeconds + "}";
        try {
            String baseUrl = serverUrl.endsWith("/")
                    ? serverUrl.substring(0, serverUrl.length() - 1)
                    : serverUrl;
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(baseUrl + "/api/demo/policy"))
                    .timeout(Duration.ofSeconds(5))
                    .header("Accept", "application/json")
                    .header("Content-Type", "application/json")
                    .header("X-API-Key", apiKey.trim())
                    .POST(HttpRequest.BodyPublishers.ofString(body))
                    .build();
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                System.out.println("Rate limit update failed (HTTP " + response.statusCode() + "): " + response.body());
                return;
            }

            if (tokenBucket) {
                tokenBucketCapacity = requestLimit;
                tokenBucketRefillTokens = refillTokens;
                tokenBucketRefillIntervalSeconds = durationSeconds;
                printWrapped("Applied: bucket capacity " + requestLimit + ", refill "
                        + refillTokens + " tokens every " + durationSeconds + " sec.");
            } else {
                slidingWindowRequestLimit = requestLimit;
                slidingWindowDurationSeconds = durationSeconds;
                printWrapped("Applied: " + requestLimit + " requests per " + durationSeconds + " sec.");
            }
            System.out.println("This runtime setting resets when the gateway restarts.");
        } catch (IOException | InterruptedException e) {
            System.out.println("Could not update the gateway rate limit: " + e.getMessage());
            if (e instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
        }
    }

    private Integer readPositiveInt(String label, int defaultValue) {
        System.out.print(label + " [" + defaultValue + "]: ");
        String value = scanner.nextLine().trim();
        if (value.isEmpty()) return defaultValue;
        try {
            int parsed = Integer.parseInt(value);
            if (parsed > 0) return parsed;
        } catch (NumberFormatException ignored) {
            // Report a single user-facing validation message below.
        }
        System.out.println("Enter a whole number greater than zero.");
        return null;
    }

    private Long readPositiveLong(String label, long defaultValue) {
        System.out.print(label + " [" + defaultValue + "]: ");
        String value = scanner.nextLine().trim();
        if (value.isEmpty()) return defaultValue;
        try {
            long parsed = Long.parseLong(value);
            if (parsed > 0) return parsed;
        } catch (NumberFormatException ignored) {
            // Report a single user-facing validation message below.
        }
        System.out.println("Enter a whole number greater than zero.");
        return null;
    }

    private static boolean isDemoApiKey(String key) {
        return "thx-test-key-1".equals(key) || "thx-test-key-2".equals(key);
    }

    private boolean loadCurrentDemoPolicy() {
        try {
            String baseUrl = serverUrl.endsWith("/")
                    ? serverUrl.substring(0, serverUrl.length() - 1)
                    : serverUrl;
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(baseUrl + "/api/demo/policy"))
                    .timeout(Duration.ofSeconds(5))
                    .header("Accept", "application/json")
                    .header("X-API-Key", apiKey.trim())
                    .GET()
                    .build();
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                System.out.println("Could not load current gateway settings (HTTP " + response.statusCode() + ").");
                return false;
            }

            String body = response.body();
            if ("thx-test-key-1".equals(apiKey)) {
                if (!body.contains("\"algorithm\":\"TOKEN_BUCKET\"")) {
                    System.out.println("This demo client's gateway policy is not Token Bucket.");
                    return false;
                }
                tokenBucketCapacity = (int) jsonLong(body, "capacity", tokenBucketCapacity);
                tokenBucketRefillTokens = (int) jsonLong(body, "refillTokens", tokenBucketRefillTokens);
                tokenBucketRefillIntervalSeconds = jsonLong(
                        body, "refillIntervalSeconds", tokenBucketRefillIntervalSeconds);
                tokenBucketSettingsLoaded = true;
            } else {
                if (!body.contains("\"algorithm\":\"SLIDING_WINDOW\"")) {
                    System.out.println("This demo client's gateway policy is not Sliding Window.");
                    return false;
                }
                slidingWindowRequestLimit = (int) jsonLong(body, "requestLimit", slidingWindowRequestLimit);
                slidingWindowDurationSeconds = jsonLong(body, "windowSeconds", slidingWindowDurationSeconds);
                slidingWindowSettingsLoaded = true;
            }
            return true;
        } catch (IOException | InterruptedException e) {
            System.out.println("Could not load gateway settings: " + e.getMessage());
            if (e instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            return false;
        }
    }

    private static long jsonLong(String json, String field, long fallback) {
        Matcher matcher = Pattern.compile("\\\"" + Pattern.quote(field) + "\\\"\\s*:\\s*(\\d+)")
                .matcher(json);
        if (!matcher.find()) return fallback;
        try {
            return Long.parseLong(matcher.group(1));
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    private HttpRequest buildHttpRequest() {
        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(URI.create(serverUrl + endpoint))
                .timeout(Duration.ofSeconds(5))
                .header("Accept", "application/json");

        if (apiKey != null && !apiKey.isBlank()) {
            builder.header("X-API-Key", apiKey.trim());
        }

        if ("POST".equalsIgnoreCase(httpMethod)) {
            builder.POST(HttpRequest.BodyPublishers.ofString("{}"));
            builder.header("Content-Type", "application/json");
        } else {
            builder.GET();
        }

        return builder.build();
    }

    private static String maskApiKey(String key) {
        if (key == null || key.isBlank()) {
            return "[NONE]";
        }
        String clean = key.trim();
        if (clean.length() <= 6) {
            return "***";
        }
        return clean.substring(0, 4) + "****" + clean.substring(clean.length() - 2);
    }

    private static String getReasonPhrase(int statusCode) {
        return switch (statusCode) {
            case 200 -> "OK";
            case 400 -> "Bad Request";
            case 401 -> "Unauthorized";
            case 403 -> "Forbidden";
            case 404 -> "Not Found";
            case 405 -> "Method Not Allowed";
            case 429 -> "Too Many Requests";
            case 500 -> "Internal Server Error";
            default -> "HTTP " + statusCode;
        };
    }
}
