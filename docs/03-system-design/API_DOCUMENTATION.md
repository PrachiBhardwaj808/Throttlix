# REST API Documentation — Throttlix

## 1. Overview & Conventions
This document details the RESTful HTTP API contracts exposed by the **Throttlix Platform**.

- **Base URL:** `http://localhost:8080/throttlix-backend/api/v1`
- **Data Format:** JSON (`Content-Type: application/json; charset=UTF-8`)
- **Authentication Header:** `X-API-Key: <plaintext_secret>` (required on all protected gateway endpoints)

---

## 2. Standard HTTP Status Codes

| Code | Status Text | Usage Condition |
| :---: | :--- | :--- |
| `200` | `OK` | Request succeeded; returned with requested data or forwarded backend response. |
| `201` | `Created` | Resource successfully created (Client, Key, Policy). |
| `400` | `Bad Request` | Request validation failure (malformed JSON, invalid query parameters). |
| `401` | `Unauthorized` | Missing or unrecognized `X-API-Key` header. |
| `403` | `Forbidden` | Valid API key provided, but account or key is deactivated/revoked. |
| `404` | `Not Found` | Target resource or route does not exist. |
| `429` | `Too Many Requests` | Request rate limit exceeded; client must wait until quota refills. |
| `500` | `Internal Server Error` | Unexpected server or database exception; generic error message returned. |

---

## 3. Rate-Limit Telemetry Headers
Every response from a Throttlix-managed endpoint includes these headers:

```http
X-RateLimit-Limit: 100
X-RateLimit-Remaining: 84
X-RateLimit-Reset: 1735689600
```

When quota is exhausted (`429 Too Many Requests`):
```http
HTTP/1.1 429 Too Many Requests
Content-Type: application/json
X-RateLimit-Limit: 100
X-RateLimit-Remaining: 0
Retry-After: 12
X-RateLimit-Reset: 1735689612

{
  "error": "RATE_LIMIT_EXCEEDED",
  "message": "Rate limit exceeded. Please retry after 12 seconds.",
  "retryAfter": 12
}
```

---

## 4. Endpoint Specifications

### 4.1 Client Management Endpoints

#### `POST /clients`
Creates a new client organization.

- **Request Headers:** `Content-Type: application/json`
- **Request Body:**
  ```json
  {
    "name": "Acme Corp"
  }
  ```
- **Response `201 Created`:**
  ```json
  {
    "clientId": 1,
    "name": "Acme Corp",
    "active": true,
    "createdAt": "2026-11-06T12:00:00Z"
  }
  ```

---

#### `POST /clients/{id}/keys`
Generates a new API key for the specified client. Plaintext secret is returned **only once**.

- **Parameters:** `id` (path, required, integer) — Client ID.
- **Request Body:**
  ```json
  {
    "name": "Production Key"
  }
  ```
- **Response `201 Created`:**
  ```json
  {
    "apiKeyId": 1,
    "clientId": 1,
    "name": "Production Key",
    "apiKey": "tk_live_9a8b7c6d5e4f3a2b1c0d9e8f7a6b5c4d",
    "createdAt": "2026-11-06T12:05:00Z",
    "warning": "Store this key securely. It will not be shown again."
  }
  ```

---

#### `PATCH /keys/{id}/deactivate`
Deactivates an active API key immediately.

- **Parameters:** `id` (path, required, integer) — API Key ID.
- **Response `200 OK`:**
  ```json
  {
    "apiKeyId": 1,
    "active": false,
    "revokedAt": "2026-11-06T12:30:00Z",
    "message": "API key successfully revoked"
  }
  ```

---

### 4.2 Policy Management Endpoints

#### `POST /policies`
Creates a rate-limiting policy.

- **Request Body:**
  ```json
  {
    "name": "Standard Tier",
    "algorithm": "TOKEN_BUCKET",
    "requestLimit": 100,
    "windowSeconds": 60,
    "enabled": true
  }
  ```
- **Response `201 Created`:**
  ```json
  {
    "policyId": 1,
    "name": "Standard Tier",
    "algorithm": "TOKEN_BUCKET",
    "requestLimit": 100,
    "windowSeconds": 60,
    "enabled": true,
    "createdAt": "2026-11-06T12:10:00Z"
  }
  ```

---

### 4.3 Protected Gateway Demo Endpoints

Protected gateway endpoints sit at `/api/products`, `/api/users`, and `/api/limit` on the live `GatewayServer` (`http://localhost:8080`).

#### Preconfigured Demo Clients & Keys (`database/seed-demo.sql`)
- **Demo Client 1 (`client-analytics`):**
  - **API Key (demo):** `thx-test-key-1` (SHA-256 hash stored in `api_keys`)
  - **Policy (`pol-analytics`):** `TOKEN_BUCKET` — Capacity `10`, Refill `5` tokens / `1000 ms`
- **Demo Client 2 (`client-mobile`):**
  - **API Key (demo):** `thx-test-key-2` (SHA-256 hash stored in `api_keys`)
  - **Policy (`pol-mobile`):** `SLIDING_WINDOW` — Limit `5` requests / `10` seconds

#### `GET /api/products` (Demo Request Example)
- **PowerShell `curl.exe` Request:**
  ```powershell
  curl.exe -i -H "X-API-Key: thx-test-key-1" http://localhost:8080/api/products
  ```
- **Response `200 OK` (Allowed):**
  ```json
  {
    "status": "ALLOWED",
    "requestId": "REQ-1001",
    "clientId": "client-analytics",
    "endpoint": "/api/products",
    "algorithm": "TOKEN_BUCKET",
    "limit": 10,
    "remainingCapacity": 9,
    "data": [
      {"id": 101, "name": "Cloud Microservice API", "tier": "Enterprise"},
      {"id": 102, "name": "Event Stream Processor", "tier": "Standard"}
    ]
  }
  ```
- **Response `429 Too Many Requests` (Quota Exceeded):**
  ```json
  {
    "status": "REJECTED",
    "statusCode": 429,
    "clientId": "client-analytics",
    "message": "Token Bucket rate limit exceeded",
    "remainingCapacity": 0,
    "retryAfterSeconds": 1
  }
  ```
- **Response `401 Unauthorized` (Missing or Invalid `X-API-Key`):**
  ```json
  {
    "status": "UNAUTHORIZED",
    "statusCode": 401,
    "message": "Invalid or revoked API key"
  }
  ```

---

### 4.4 Observability & Analytics Endpoints

#### `GET /api/analytics`
Returns live aggregate traffic statistics computed from MySQL `request_logs` and `api_keys`.

- **Response `200 OK`:**
  ```json
  {
    "status": "SUCCESS",
    "totalRequests": 42,
    "successfulRequests": 34,
    "blockedRequests": 6,
    "activeApiKeys": 2,
    "algorithmStats": [
      {"algorithm": "TOKEN_BUCKET", "total": 28, "allowed": 24, "rejected": 4},
      {"algorithm": "SLIDING_WINDOW", "total": 12, "allowed": 10, "rejected": 2}
    ],
    "topEndpoints": [
      {"endpoint": "/api/products", "total": 28, "allowed": 24, "rejected": 4}
    ],
    "clientUsage": [
      {"client": "client-analytics", "total": 28, "allowed": 24, "rejected": 4}
    ],
    "volumeOverTime": [
      {"time": "13:45:10", "total": 12, "allowed": 10, "rejected": 2, "avgLatency": 11}
    ]
  }
  ```

#### `GET /api/logs`
Returns paginated, filterable request logs persisted in MySQL `request_logs` (`page`, `pageSize`, `search`, `status`, `endpoint`, `algorithm`).
