# Throttlix Architecture

This describes the implementation used by the current launch scripts. The local backend is `GatewayServer`, which uses Java's embedded `com.sun.net.httpserver.HttpServer` on port 8080. The Maven project also retains servlet/WAR configuration, but Tomcat is not required by the documented local workflow.

## Runtime view

```mermaid
flowchart LR
    Consumers[CLI / curl / API consumers] -->|HTTP + X-API-Key| Gateway[Java GatewayServer :8080]
    Browser[React dashboard :5173] -->|/api through Vite proxy| Gateway
    Gateway --> Auth[ApiKeyAuthService]
    Gateway --> Policies[RateLimiterService]
    Policies --> TokenBucket[TokenBucketRateLimiter]
    Policies --> SlidingWindow[SlidingWindow]
    Gateway --> Telemetry[RequestLogService and analytics]
    Auth --> DAO[JDBC DAOs]
    Policies --> DAO
    Telemetry --> DAO
    DAO --> Database[(MySQL :3306)]
    Gateway -->|200 allowed| Consumers
    Gateway -->|429 limited| Consumers
```

## Main parts

| Component | Code | Role |
| --- | --- | --- |
| Gateway server | `backend/src/main/java/com/throttlix/server/GatewayServer.java` | Listens on HTTP, routes API calls, runs authentication/rate checks, returns JSON |
| Server entry point | `backend/src/main/java/com/throttlix/server/ServerConsole.java` | Starts the gateway from `./run-console.sh` |
| Interactive client | `backend/src/main/java/com/throttlix/client/ClientConsole.java` | Sends single or burst requests; configures demo limits |
| Authentication | `backend/src/main/java/com/throttlix/auth/ApiKeyAuthService.java` | Resolves API keys to clients; hashes stored keys |
| Policy service | `backend/src/main/java/com/throttlix/service/RateLimiterService.java` | Loads a client's policy and delegates to its limiter |
| Token Bucket | `backend/src/main/java/com/throttlix/algorithm/tokenbucket/` | Tracks token capacity, consumption, and elapsed-time refill |
| Sliding Window | `backend/src/main/java/com/throttlix/algorithm/slidingwindow/` | Tracks request timestamps and removes timestamps outside the rolling window |
| Persistence | `backend/src/main/java/com/throttlix/dao/`, `database/` | Stores clients, key hashes, policies, logs, and analytics through JDBC |
| Frontend API client | `frontend/src/services/api.ts` | Makes browser HTTP calls to Java routes |
| Frontend polling | `frontend/src/context/TelemetryContext.tsx` | Refreshes dashboard data and health state |

## Request lifecycle

1. A client sends a request to a protected path such as `/api/products`, with `X-API-Key`.
2. Java authenticates the key and resolves the client's policy.
3. The selected limiter evaluates the current request under a per-client synchronized state.
4. Allowed requests return HTTP 200. Rejected requests return HTTP 429, `X-RateLimit-Remaining: 0`, and `Retry-After`.
5. The gateway records the outcome for logs and analytics.

## Frontend connection

The dashboard runs separately in Vite on port 5173. In development, `frontend/vite.config.ts` proxies `/api` calls to `VITE_API_BASE_URL`, defaulting to `http://localhost:8080`. The browser never connects to Java internals or MySQL directly. See [Frontend and Java Integration](FRONTEND_BACKEND_INTEGRATION.md).

## Persistence and runtime policy scope

MySQL persists client/key/policy records and request telemetry. Built-in demo keys and policies allow standalone rate-limit demonstrations when MySQL is unavailable, but that fallback does not persist dashboard analytics. Demo policy values changed from CLI option 8 are held in the gateway process and reset when it restarts.

## Build and test

Start the local services with `./run-console.sh`, `cd frontend && npm ci && npm run dev`, and optionally `./run-client.sh`. Run backend tests with `cd backend && mvn test`; build and lint the frontend with `cd frontend && npm run build && npm run lint`.
