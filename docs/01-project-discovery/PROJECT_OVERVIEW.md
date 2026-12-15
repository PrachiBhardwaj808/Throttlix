# Project Overview — Throttlix

## What it does

Throttlix is a Java API gateway demonstration. It authenticates API keys, applies either Token Bucket or Sliding Window limits, returns HTTP 200 or 429 decisions, and records request telemetry. A React dashboard displays health, request logs, and MySQL-backed analytics. An interactive Java client sends individual requests and configurable bursts.

The current gateway exposes demo routes such as `/api/products`, `/api/users`, and `/api/limit`. The local implementation returns mock protected-resource data; it does not proxy to an independently configured production service.

## Runtime components

- **Java 21 gateway:** `GatewayServer` uses Java's embedded `com.sun.net.httpserver.HttpServer`, listening on port 8080 by default.
- **Rate-limit engine:** per-client Token Bucket and rolling Sliding Window state.
- **Persistence:** JDBC connects to MySQL for configured clients, API-key hashes, policies, logs, and analytics. Built-in demo data can support requests while MySQL is unavailable, but does not persist dashboard history.
- **Web dashboard:** React + TypeScript + Vite on port 5173. Vite proxies `/api` calls to Java; the browser never connects directly to MySQL.
- **Interactive client:** Java `ClientConsole` uses `HttpClient` to send requests to the gateway.

## Request overview

```mermaid
sequenceDiagram
    participant Client as CLI / curl / API client
    participant Gateway as Java GatewayServer :8080
    participant Auth as API key authentication
    participant Limiter as Token Bucket / Sliding Window
    participant DB as MySQL
    Client->>Gateway: Request + X-API-Key
    Gateway->>Auth: Resolve client
    Auth->>DB: Look up active key (if database is configured)
    Auth-->>Gateway: Client identity
    Gateway->>Limiter: Evaluate policy
    alt Allowed
        Limiter-->>Gateway: Allowed + remaining quota
        Gateway-->>Client: HTTP 200
    else Limited
        Limiter-->>Gateway: Denied + retry time
        Gateway-->>Client: HTTP 429 + Retry-After
    end
    Gateway->>DB: Persist request telemetry when available
```

## Demo rate-limit controls

The demo clients are seeded as:

| API key | Algorithm | Default |
| --- | --- | --- |
| `thx-test-key-1` | Token Bucket | Capacity 10; refill 5 tokens per second |
| `thx-test-key-2` | Sliding Window | 5 requests per 10 seconds |

CLI option 8 allows changing demo capacity/refill or window limit/duration for the running gateway session. Option 9 exits the client. In the CLI burst table, `NOW/LEFT` shows whole request slots before the current attempt and after it; for example, `1/0` means the request consumed the one available slot.

## Local workflow

See [Development Workflow](../DEVELOPMENT_WORKFLOW.md) for prerequisites and commands. The short version is:

1. Start MySQL and load `database/mysql-schema.sql` and `database/seed-demo.sql` when persisted dashboard data is needed.
2. Run `./run-console.sh` at the repository root.
3. Run `cd frontend && npm ci && npm run dev` in another terminal.
4. Optionally run `./run-client.sh` in a third terminal to generate traffic.

See [Architecture](../ARCHITECTURE.md), [Flow](../FLOW.md), [HTTP API](../03-system-design/API_DOCUMENTATION.md), and [Codebase Guide](../CODEBASE_GUIDE.md) for implementation details.
