# Throttlix Request and Data Flow

## Protected API request

```mermaid
sequenceDiagram
    participant Client as Java CLI / curl / external client
    participant Gateway as GatewayServer :8080
    participant Auth as ApiKeyAuthService
    participant Policy as RateLimiterService
    participant Limiter as Token Bucket or Sliding Window
    participant Logs as RequestLogService
    participant DB as MySQL
    Client->>Gateway: GET /api/products + X-API-Key
    Gateway->>Auth: Authenticate key
    Auth->>DB: Find active key hash and client
    DB-->>Auth: Client identity (or fallback)
    Auth-->>Gateway: Authenticated client
    Gateway->>Policy: Resolve client's policy
    Policy->>Limiter: Evaluate request at current time
    Limiter-->>Policy: Allowed/limited + remaining capacity
    Policy-->>Gateway: RateLimitResult
    alt Request allowed
        Gateway-->>Client: HTTP 200 + X-RateLimit-Remaining
    else Request limited
        Gateway-->>Client: HTTP 429 + Retry-After + remaining 0
    end
    Gateway->>Logs: Record decision and latency
    Logs->>DB: Persist telemetry when MySQL is available
```

## Dashboard data flow

```mermaid
sequenceDiagram
    participant Browser as React dashboard
    participant Vite as Vite :5173
    participant Java as GatewayServer :8080
    participant Service as Java services / JDBC
    participant DB as MySQL
    Browser->>Vite: GET /api/analytics and /api/logs
    Vite->>Java: Proxy request to backend URL
    Java->>Service: Read analytics/log data
    Service->>DB: Query persisted telemetry
    DB-->>Service: Rows and aggregates
    Service-->>Java: Data transfer objects
    Java-->>Vite: JSON response
    Vite-->>Browser: JSON response
```

Analytics and recent logs refresh every 3 seconds. The dashboard checks `/api/health` on startup and every 15 seconds. Management screens use the same HTTP path to list or modify clients, API keys, and policies.

## CLI burst quota display

The burst table's `NOW/LEFT` value distinguishes the capacity immediately before the current attempt from remaining capacity after it. `1/0` means one slot was available, the request passed, and it consumed that slot. A limited request shows `0/0`. `Retry-After` communicates when a rejected request is expected to become eligible again.

## Key routes

| Purpose | Route |
| --- | --- |
| Health | `GET /api/health` |
| Protected demo traffic | `GET /api/products`, `/api/users`, `/api/limit` |
| Runtime demo policy | `GET/POST /api/demo/policy` |
| Dashboard analytics | `GET /api/analytics` |
| Traffic logs | `GET /api/logs` |
| Client and key management | `/api/clients`, `/api/keys` |
| Policy management | `/api/policies` |

See [API Documentation](03-system-design/API_DOCUMENTATION.md) for methods, request shapes, and response details.
