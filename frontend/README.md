# Throttlix Admin Dashboard

React + TypeScript dashboard built with Vite. It uses the Java gateway HTTP API for health, analytics, logs, client/key management, and rate-limit policies.

## Run locally

Start the Java gateway from the repository root in another terminal:

```bash
./run-console.sh
```

Then, from this directory:

```bash
npm ci
npm run dev
```

Open <http://localhost:5173>. Vite proxies `/api` to `http://localhost:8080` by default. To point the dev server to a different Java API, set `VITE_API_BASE_URL` in `.env.local`.

The browser does not connect to MySQL. Java handles API calls and loads persisted dashboard telemetry using JDBC. Start and seed MySQL to use the database-backed analytics, logs, keys, and policies.

## Checks

```bash
npm run build
npm run lint
```

For the full Java, database, frontend, and CLI workflow, see [Development Workflow](../docs/DEVELOPMENT_WORKFLOW.md). For the browser-to-Java request path, see [Frontend and Java Integration](../docs/FRONTEND_BACKEND_INTEGRATION.md).
