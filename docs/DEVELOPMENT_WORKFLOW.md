# Development and Demo Workflow

This guide describes the current local development setup for Throttlix. Run commands from the repository root unless the command changes directory.

## Prerequisites

- Java 21
- Maven 3.9 or newer
- Node.js 20 or newer and npm
- MySQL 8.x for persisted keys, policies, request logs, and dashboard analytics

The Java gateway can run with built-in in-memory demo keys and policies when MySQL is unavailable. Database-backed dashboard pages require MySQL.

## 1. Prepare MySQL

Start MySQL, then initialize the schema and demo data once:

```bash
mysql -u root -p < database/mysql-schema.sql
mysql -u root -p < database/seed-demo.sql
```

The default connection is `jdbc:mysql://localhost:3306/throttlix`, user `root`, and an empty password. Configure `DB_URL`, `DB_USERNAME`, and `DB_PASSWORD` to override these values. The same settings can be supplied in `backend/src/main/resources/application.properties`.

Demo credentials and default policies:

| API key | Algorithm | Default policy |
| --- | --- | --- |
| `thx-test-key-1` | Token Bucket | Capacity 10; refill 5 tokens per second |
| `thx-test-key-2` | Sliding Window | 5 requests per 10 seconds |
| `thx-invalid-key-xyz` | Invalid key demo | Returns HTTP 401 |

## 2. Start the Java gateway

In Terminal 1, from the repository root:

```bash
./run-console.sh
```

This compiles the current Java source and starts `com.throttlix.server.ServerConsole` / `GatewayServer` on port 8080. Check it with:

```bash
curl -i http://localhost:8080/api/health
```

Stop the gateway with **Control+C** in Terminal 1.

## 3. Start the React dashboard

In Terminal 2:

```bash
cd frontend
npm ci
npm run dev
```

Open <http://localhost:5173>. Vite forwards browser requests under `/api` to the Java gateway at `http://localhost:8080`. The dashboard loads analytics and recent logs every 3 seconds and checks gateway health every 15 seconds. It does not connect to MySQL directly; Java reads the database and returns JSON.

Stop Vite with **Control+C** in Terminal 2.

## 4. Send requests from the interactive client

In Terminal 3, from the repository root:

```bash
./run-client.sh
```

The menu options are:

| Option | Action |
| --- | --- |
| 1 | Send one API request |
| 2 | Run a burst, with a request count and optional inter-request delay |
| 3 | Enter an API key securely |
| 4 | Change endpoint and HTTP method |
| 5 | View request configuration |
| 6 | Select a demo key |
| 7 | Change gateway URL |
| 8 | Configure demo rate-limit values |
| 9 | Exit |

Option 8 changes the demo Token Bucket capacity, refill amount, and refill interval, or the Sliding Window request limit and window duration. The override applies to the current gateway process and is reset when that process restarts.

In burst output, `NOW/LEFT` means whole request slots available immediately before the attempt / slots left after it. For example, `1/0` means the current call used the one available slot. A denied request shows `0/0`. `Retry-After` shows when another request is expected to become eligible.

## 5. Manual HTTP requests

With the gateway running, send a demo request:

```bash
curl -i -H 'X-API-Key: thx-test-key-1' http://localhost:8080/api/products
```

Use `thx-test-key-2` to exercise Sliding Window behavior or an invalid key to see HTTP 401. Allowed requests return HTTP 200; requests over policy return HTTP 429 with `X-RateLimit-Remaining` and `Retry-After` headers.

## Tests and builds

Backend tests:

```bash
cd backend
mvn test
```

Frontend production build and lint:

```bash
cd frontend
npm ci
npm run build
npm run lint
```

## Troubleshooting

- **Port 8080 is busy:** stop the other gateway process before running `./run-console.sh`.
- **Dashboard says the backend is down:** start the Java gateway and check `http://localhost:8080/api/health`.
- **Dashboard has no analytics or logs:** start MySQL, load the schema and seed files, and verify the `DB_*` settings. In-memory demo fallback supports gateway requests but does not persist analytics.
- **Changes to demo limits are gone after restart:** option 8 configures in-memory settings for the current gateway session. Reapply them after restarting the gateway.
