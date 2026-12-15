# Throttlix Codebase Guide

This guide maps the current source tree and points to the main files for common changes. The project includes both an embedded HTTP gateway launch path and servlet adapters in `controller/`; the root `run-console.sh` script starts the embedded `GatewayServer` implementation.

## Repository map

```text
Throttlix/
├── backend/
│   ├── pom.xml
│   └── src/
│       ├── main/java/com/throttlix/
│       ├── main/resources/application.properties
│       └── test/java/com/throttlix/
├── frontend/
│   ├── package.json
│   ├── vite.config.ts
│   └── src/
├── database/
│   ├── mysql-schema.sql
│   └── seed-demo.sql
├── docs/
├── run-console.sh
└── run-client.sh
```

## Java backend

| Package or file | What it does |
| --- | --- |
| `server/GatewayServer.java` | Creates the embedded HTTP server, registers `/api` routing, applies auth/rate limiting, and returns responses |
| `server/ServerConsole.java` | Gateway command-line entry point used by `run-console.sh` |
| `client/ClientConsole.java` | Interactive client menu, HTTP requests, burst table, runtime demo policy editing |
| `auth/ApiKeyAuthService.java` | Authenticates keys, hashes key material, and provides built-in demo fallback |
| `algorithm/tokenbucket/TokenBucket.java` | Tracks fractional tokens, capacity, refill, and retry timing |
| `algorithm/tokenbucket/TokenBucketRateLimiter.java` | Maintains one synchronized token bucket per client |
| `algorithm/slidingwindow/SlidingWindow.java` | Applies the rolling-window request policy |
| `algorithm/slidingwindow/SlidingWindowState.java` | Stores timestamps and removes timestamps outside the active window |
| `core/RateLimitPolicy.java` | Policy parameters for either limiter |
| `core/RateLimitResult.java` | Allowed/limited outcome, remaining capacity, retry delay, and message |
| `service/RateLimiterService.java` | Resolves a client's policy and dispatches to the configured algorithm |
| `service/ApiKeyManagementService.java` | API-key creation, listing, and revocation operations |
| `service/PolicyManagementService.java` | Policy creation, update, assignment, and deletion operations |
| `service/RequestLogService.java` | Request-log persistence and analytics queries |
| `dao/` | JDBC queries for clients, keys, policies, and request logs |
| `database/DatabaseConfig.java` | Loads MySQL connection values from environment or `application.properties` |
| `controller/` | Servlet adapters retained in the codebase; root launch scripts use `GatewayServer` |
| `util/ManagementJsonSupport.java` | JSON parsing/serialization for management API responses |

## React frontend

| Path | What it does |
| --- | --- |
| `src/main.tsx`, `src/App.tsx` | React bootstrap and main app/page selection |
| `src/pages/DashboardPage.tsx` | Traffic summary and recent activity view |
| `src/pages/AnalyticsPage.tsx` | Aggregate usage charts |
| `src/pages/TrafficLogsPage.tsx` | Filtered/paginated request log view |
| `src/pages/ApiKeysPage.tsx` | Client and key management UI |
| `src/pages/PoliciesPage.tsx` | Rate-limit policy management UI |
| `src/services/api.ts` | Axios calls to the Java `/api` routes |
| `src/context/TelemetryContext.tsx` | Shared health, analytics, and recent-log polling |
| `src/types/throttlix.ts` | Frontend API and UI data types |
| `vite.config.ts` | Local `/api` proxy to the Java gateway |

## Database files

- `database/mysql-schema.sql` creates the MySQL database and tables.
- `database/seed-demo.sql` inserts demo clients, API-key hashes, and default policies.
- JDBC settings default to `jdbc:mysql://localhost:3306/throttlix`, user `root`, blank password. Override with `DB_URL`, `DB_USERNAME`, and `DB_PASSWORD`.

## Common changes

- **Add an HTTP route:** update routing in `GatewayServer.java`, then describe it in `docs/03-system-design/API_DOCUMENTATION.md`.
- **Change a rate-limit algorithm:** edit the relevant class under `algorithm/` and its unit tests under `backend/src/test/java/com/throttlix/algorithm/`.
- **Change a policy field or DB query:** inspect `core/RateLimitPolicy.java`, `service/PolicyManagementService.java`, `dao/RateLimitPolicyDAO.java`, and the database schema together.
- **Change dashboard requests:** update `frontend/src/services/api.ts` and the matching Java route; keep TypeScript types in `frontend/src/types/throttlix.ts` aligned.
- **Change burst output:** edit `client/ClientConsole.java` and `backend/src/test/java/com/throttlix/client/ClientConsoleTableTest.java`.
- **Change demo limit defaults:** update the fallback policies in `RateLimiterService.java` and the matching records in `database/seed-demo.sql`.

## Launch and verification commands

```bash
# From repository root: start Java gateway
./run-console.sh

# In another terminal, from repository root: start Java client
./run-client.sh

# In another terminal, start frontend
cd frontend && npm ci && npm run dev

# Backend tests
cd backend && mvn test

# Frontend build and lint
cd frontend && npm run build && npm run lint
```

See [Development Workflow](DEVELOPMENT_WORKFLOW.md), [Architecture](ARCHITECTURE.md), [Flow](FLOW.md), and [HTTP API](03-system-design/API_DOCUMENTATION.md) for end-to-end detail.
