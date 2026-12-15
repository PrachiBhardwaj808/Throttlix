# Throttlix — Intelligent API Traffic Management Platform

[![Java Version](https://img.shields.io/badge/Java-21%20LTS-orange.svg)](https://www.oracle.com/java/)
[![Database](https://img.shields.io/badge/MySQL-8.x-blue.svg)](https://www.mysql.com/)
[![Frontend](https://img.shields.io/badge/React-19%20%7C%20TypeScript-cyan.svg)](https://react.dev/)
[![License](https://img.shields.io/badge/License-MIT-green.svg)](LICENSE)

**Throttlix** is an intelligent, high-throughput API traffic management and rate-limiting gateway designed to sit between external client applications and protected downstream backend services. It validates caller identity via API keys, enforces thread-safe rate-limiting policies (Token Bucket and Sliding Window), permits allowed traffic, rejects excess requests with HTTP `429 Too Many Requests`, and records comprehensive telemetry for operational observability.

---

## 1. Problem Being Solved
When APIs experience sudden traffic bursts—such as flash sales, automated scraping bots, or client-side retry loops—downstream backend services become overwhelmed:
- Server resources (CPU, memory, threads, database connection pools) become exhausted, resulting in degraded latency or cascading outages.
- A single aggressive or malfunctioning consumer consumes an unfair share of system capacity, starving legitimate users.
- Engineering teams lack real-time visibility into which API keys or endpoints are generating excessive traffic.
- Rate limits hardcoded into backend business endpoints are rigid and difficult to update.

**Throttlix** solves this by establishing a lightweight, deterministic traffic-control gateway at the perimeter that enforces usage quotas fairly, transparently, and observably before backend work begins.

---

## 2. Key Features

- **API Key Lifecycle Management:** Generation, secure SHA-256 hash persistence, and instant revocation of client API credentials.
- **Header-Based Authentication:** High-performance validation of `X-API-Key` headers on incoming HTTP requests.
- **Concurrency-Safe Rate Limiting:**
  - **Token Bucket Algorithm:** Accommodates short bursts while enforcing steady-state request velocity.
  - **Sliding Window Algorithm:** Tracks rolling request timestamps to eliminate fixed-window boundary burst exploits.
- **Configurable Dynamic Policies:** Associate custom request limits, time windows, and algorithm selections with specific clients.
- **HTTP 429 & Telemetry Headers:** Returns `X-RateLimit-Limit`, `X-RateLimit-Remaining`, and `Retry-After` when appropriate.
- **MySQL Telemetry Logging:** Records every request outcome (status, route, latency, allowed flag) via raw JDBC without exposing raw secrets.
- **Interactive React Dashboard:** Shows traffic volume, allowed vs. rejected distributions, active keys, latency graphs, policies, and request logs using the Java HTTP API.
- **Interactive Java CLI:** Sends single requests and traffic bursts, and lets you configure demo Token Bucket capacity/refill and Sliding Window limit/duration.
- **Readable Burst Quota:** Displays `NOW/LEFT` in each burst row: available request slots before the attempt and slots remaining afterward.

---

## 3. Technology Stack

| Layer | Technologies | Purpose |
| :--- | :--- | :--- |
| **Backend Core** | Java 21 LTS | High-performance core runtime and concurrency primitives. |
| **Web/API Runtime** | Java `HttpServer` (`GatewayServer`) | Embedded HTTP server used by the local gateway on port 8080. |
| **Build Tool** | Apache Maven 3.9+ | Java dependency management, compilation, and tests. |
| **Database** | MySQL 8.x & JDBC | Durable persistence of clients, keys, policies, and audit logs. |
| **JSON Processing** | Java utilities | HTTP JSON payload parsing and serialization. |
| **Testing** | JUnit 5 & Mockito | Unit, concurrency, and isolated service testing. |
| **Frontend UI** | React 19, TypeScript, Vite | Modern, typed Single Page Application (SPA) dashboard. |
| **Styling & Charts** | Tailwind CSS v4, Recharts | Utility-first responsive design and dynamic analytics charts. |

> **Runtime note:** The local gateway is launched with `GatewayServer` using Java's embedded HTTP server. Maven retains servlet/WAR configuration for legacy adapters, but the documented local workflow does not require Tomcat.

---

## 4. System Architecture Overview

```mermaid
flowchart LR
    Client[CLI / curl / API consumer] -->|HTTP + X-API-Key| Gateway[Java GatewayServer\nlocalhost:8080]
    Browser[React dashboard\nlocalhost:5173] -->|/api via Vite proxy| Gateway
    Gateway --> Auth[API key authentication]
    Gateway --> Policy[Policy lookup]
    Policy --> TB[Token Bucket]
    Policy --> SW[Sliding Window]
    Gateway --> Logs[Request log and analytics services]
    Auth --> DB[(MySQL via JDBC)]
    Policy --> DB
    Logs --> DB
    Gateway -->|HTTP 200 allowed| Client
    Gateway -->|HTTP 429 limited| Client
```

---

## 5. Prerequisites & Environment Setup

Ensure the following tools are installed:
- **JDK 21 LTS** (`JAVA_HOME` configured)
- **Apache Maven 3.9+**
- **MySQL 8.x** (running on port `3306`)
- **Node.js 20+** and **npm 10+**

See [Development Workflow](docs/DEVELOPMENT_WORKFLOW.md) for setup, database configuration, Java and frontend startup, and troubleshooting.

---

## 6. Installation & How to Run

### 6.1 Database Initialization & Demo Seed Data
```bash
# Initialize MySQL schema and idempotent demo data
mysql -u root -p < database/mysql-schema.sql
mysql -u root -p < database/seed-demo.sql
```

The demo seed script provisions:
- **`client-analytics`** with Token Bucket policy **`pol-analytics`** (Capacity: `10`, Refill: `5` tokens / `1000 ms`) and demo API key `thx-test-key-1` (stored as SHA-256 hash).
- **`client-mobile`** with Sliding Window policy **`pol-mobile`** (Limit: `5` requests / `10 s`) and demo API key `thx-test-key-2` (stored as SHA-256 hash).

### 6.2 Backend Gateway Execution
Run the gateway from the repository root:
```bash
./run-console.sh
```
Verify backend health: `curl -i http://localhost:8080/api/health`

### 6.3 Frontend Admin Dashboard Execution
```bash
cd frontend
npm ci
npm run dev
```
Open `http://localhost:5173`. The browser calls the Java API through Vite's `/api` proxy; Java reads MySQL telemetry. Analytics and request logs refresh every 3 seconds, while the gateway health indicator refreshes every 15 seconds. The frontend never connects directly to MySQL.

### 6.4 Interactive CLI Client
In a second terminal, run the client against the gateway:
```bash
./run-client.sh
```
The client compiles the current source before starting. Select **8. Configure Demo Rate Limit** to set the demo Token Bucket capacity/refill interval or Sliding Window request limit/duration. Select **9. Exit** to close the client.

During a burst, `NOW/LEFT` means request slots available immediately before the current attempt / slots remaining after it. For example, `1/0` means the current request used the one available slot.

### 6.5 Terminal-Based API Testing
Send external HTTP requests while watching metrics update on the Admin Dashboard:

```bash
# 1. Valid Token Bucket request (HTTP 200 OK)
curl -i -H 'X-API-Key: thx-test-key-1' http://localhost:8080/api/products

# 2. Invalid API key (HTTP 401 Unauthorized)
curl -i -H 'X-API-Key: invalid-key' http://localhost:8080/api/products

# 3. Missing API key (HTTP 401 Unauthorized)
curl -i http://localhost:8080/api/products

# 4. Token Bucket burst exhaustion (triggers HTTP 429 after 10 rapid requests)
for i in $(seq 1 15); do
  curl -s -o /dev/null -w "TB request $i -> HTTP %{http_code}\n" \
    -H 'X-API-Key: thx-test-key-1' http://localhost:8080/api/products
done

# 5. Wait for Token Bucket refill and retry (HTTP 200 OK)
sleep 2
curl -i -H 'X-API-Key: thx-test-key-1' http://localhost:8080/api/products

# 6. Sliding Window enforcement (5 requests allowed / 10s, 6th returns HTTP 429)
for i in $(seq 1 7); do
  curl -s -o /dev/null -w "SW request $i -> HTTP %{http_code}\n" \
    -H 'X-API-Key: thx-test-key-2' http://localhost:8080/api/users
done
```

---

## 7. Repository Structure

```text
Throttlix/
├── backend/                        # Java gateway, CLI, services, DAOs, and tests
│   ├── src/main/java/com/throttlix/
│   │   ├── algorithm/              # Token Bucket and Sliding Window
│   │   ├── auth/                   # API key authentication
│   │   ├── client/                 # Interactive HTTP client CLI
│   │   ├── core/                   # Rate-limit policy/result contracts
│   │   ├── dao/                    # JDBC data access
│   │   ├── database/               # MySQL configuration
│   │   ├── server/                 # GatewayServer and ServerConsole
│   │   └── service/                 # Policy, auth, and telemetry services
│   └── pom.xml                     # Maven build and test configuration
├── frontend/                       # React 19 + TypeScript Vite dashboard
├── database/                       # MySQL 8.x schema and demo seed data
│   ├── mysql-schema.sql            # Active MySQL 8.x schema
│   └── seed-demo.sql               # Demo clients, API-key hashes, and policies
├── docs/                           # Requirements, design, and current workflow docs
│   ├── 01-project-discovery/
│   ├── 02-requirements/
│   ├── 03-system-design/
│   ├── 04-development/
│   ├── 07-project-management/
│   ├── ARCHITECTURE.md
│   ├── FLOW.md
│   ├── CODEBASE_GUIDE.md
│   ├── DEVELOPMENT_WORKFLOW.md
│   └── FRONTEND_BACKEND_INTEGRATION.md
├── CONTRIBUTING.md                 # Contributor guidelines
├── LICENSE                          # MIT License
├── .gitignore
└── README.md
```

---

## 8. Documentation

| Category | Document | Description |
| :--- | :--- | :--- |
| **Documentation index** | [docs/README.md](docs/README.md) | Index of the current implementation guides and project specifications. |
| **Project overview** | [PROJECT_OVERVIEW.md](docs/01-project-discovery/PROJECT_OVERVIEW.md) | Current purpose, demo behavior, and runtime components. |
| **Architecture** | [ARCHITECTURE.md](docs/ARCHITECTURE.md) | Current Java, MySQL, and React runtime components. |
| **Request flow** | [FLOW.md](docs/FLOW.md) | Protected request and dashboard telemetry paths. |
| **Code structure** | [CODEBASE_GUIDE.md](docs/CODEBASE_GUIDE.md) | Current backend and frontend implementation map. |
| **Run locally** | [DEVELOPMENT_WORKFLOW.md](docs/DEVELOPMENT_WORKFLOW.md) | MySQL, Java gateway, frontend, CLI, tests, and troubleshooting. |
| **Frontend integration** | [FRONTEND_BACKEND_INTEGRATION.md](docs/FRONTEND_BACKEND_INTEGRATION.md) | Vite proxy and browser-to-Java HTTP connection. |
| **HTTP API** | [API_DOCUMENTATION.md](docs/03-system-design/API_DOCUMENTATION.md) | Current HTTP routes and response behavior. |
| **System design** | [SYSTEM_ARCHITECTURE.md](docs/03-system-design/SYSTEM_ARCHITECTURE.md) | Link to the current architecture guide. |
| | [DATA_FLOW.md](docs/03-system-design/DATA_FLOW.md) | Link to the current flow guide. |
| | [DATABASE_DESIGN.md](docs/03-system-design/DATABASE_DESIGN.md) | MySQL tables and relationships. |
| **Requirements** | [SRS.md](docs/02-requirements/SRS.md) | Project requirements and intended scope. |
| **Decisions** | [DECISION_LOG.md](docs/07-project-management/DECISION_LOG.md) | Recorded project design decisions. |

---

## 9. Team Information
Project ownership and recorded decisions are listed in [DECISION_LOG.md](docs/07-project-management/DECISION_LOG.md).

---

## 10. License
This project is licensed under the MIT License — see the [LICENSE](LICENSE) file for details.
