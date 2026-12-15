# Frontend and Java Integration

## Components

- **React + TypeScript + Vite** renders the admin dashboard at `http://localhost:5173`.
- **Java `GatewayServer`** handles HTTP requests at `http://localhost:8080`.
- **MySQL** stores clients, API-key hashes, policies, request logs, and dashboard telemetry when configured.

The browser does not connect directly to Java classes or to MySQL. It sends HTTP requests and receives JSON responses.

```mermaid
sequenceDiagram
    participant Browser as React dashboard
    participant Vite as Vite dev server :5173
    participant Java as GatewayServer :8080
    participant Services as Java services / JDBC
    participant MySQL
    Browser->>Vite: GET /api/analytics
    Vite->>Java: Proxy GET http://localhost:8080/api/analytics
    Java->>Services: Request dashboard analytics
    Services->>MySQL: Query request_logs and api_keys
    MySQL-->>Services: Aggregate rows
    Services-->>Java: Analytics data
    Java-->>Vite: JSON response
    Vite-->>Browser: JSON response
```

## How the frontend selects the backend

`frontend/src/services/api.ts` uses relative `/api` URLs in development. `frontend/vite.config.ts` proxies `/api` to `VITE_API_BASE_URL`, which defaults to `http://localhost:8080`. Set `VITE_API_BASE_URL` in the frontend environment to use another backend host. For non-development builds, the API client uses that configured base URL directly.

## APIs used by the dashboard

| Frontend area | Java endpoint(s) |
| --- | --- |
| Gateway status indicator | `GET /api/health` |
| Dashboard and analytics charts | `GET /api/analytics` |
| Recent activity and traffic log page | `GET /api/logs` |
| Client and key management | `GET /api/clients`, `GET/POST /api/keys`, `DELETE /api/keys/{id}` |
| Policy management | `GET/POST /api/policies`, `PUT/DELETE /api/policies/{id}`, `POST /api/policies/{id}/assign` |

The dashboard fetches analytics and recent logs together every 3 seconds. Gateway health is checked on startup and every 15 seconds. These intervals are defined in `frontend/src/context/TelemetryContext.tsx` and `frontend/src/pages/TrafficLogsPage.tsx`.

## What happens to an incoming API request

The Java CLI, `curl`, or another API consumer calls a protected route such as `/api/products` with `X-API-Key`. Java authenticates the key, resolves the client's policy, applies Token Bucket or Sliding Window, and returns HTTP 200 or HTTP 429. The gateway records the decision through its request-log service. The dashboard's next poll fetches updated logs and analytics from Java.

The dashboard's own polling calls are read-only management and telemetry routes; they do not consume a demo client's rate-limit quota.

## Local run order

1. Start MySQL and load `database/mysql-schema.sql` and `database/seed-demo.sql` for persisted dashboard data.
2. Start Java from the repository root with `./run-console.sh`.
3. Start the frontend from `frontend/` with `npm ci && npm run dev`.
4. Open `http://localhost:5173`; confirm the health indicator reports the gateway is up.
5. Send a request with `./run-client.sh` or `curl` and watch the traffic appear in the dashboard.

When MySQL is unavailable, Java can still use built-in in-memory demo keys and rate-limit policies for API requests. The dashboard's database-backed logs, keys, policies, and analytics require MySQL.
