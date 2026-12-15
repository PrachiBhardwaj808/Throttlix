# Throttlix HTTP API

This document describes the routes currently handled by `com.throttlix.server.GatewayServer`.

## Connection

- Local base URL: `http://localhost:8080`
- JSON routes use `Content-Type: application/json`.
- Demo gateway requests require `X-API-Key`.
- In Vite development, the frontend calls relative `/api/...` URLs; Vite proxies them to the base URL above.

The local implementation uses these routes directly under `/api`; it does not use the old `/throttlix-backend/api/v1` prefix.

## Routes

| Method | Path | Purpose | Authentication |
| --- | --- | --- | --- |
| GET | `/api/health` | Gateway health check | None |
| GET | `/api/products`, `/api/users`, `/api/limit` | Protected demo request through the rate limiter | Valid `X-API-Key` |
| GET | `/api/clients` | List clients for the dashboard | None in current local implementation |
| GET, POST | `/api/keys` | List keys or generate a key | None in current local implementation |
| DELETE | `/api/keys/{id}` | Revoke a key | None in current local implementation |
| GET, POST | `/api/policies` | List or create policies | None in current local implementation |
| PUT, DELETE | `/api/policies/{id}` | Update or delete a policy | None in current local implementation |
| POST | `/api/policies/{id}/assign` | Assign a policy to a client | None in current local implementation |
| GET, POST | `/api/demo/policy` | Read or change a demo key's runtime limit | Valid demo `X-API-Key` |
| GET | `/api/logs` | Query paginated request logs | None in current local implementation |
| GET | `/api/analytics` or `/api/stats` | Read dashboard aggregates | None in current local implementation |

The management routes are intended for a local demonstration. Do not expose this development gateway to an untrusted network without adding administrative authentication and access controls.

## Protected gateway requests

Send a demo key in the `X-API-Key` header:

```bash
curl -i -H 'X-API-Key: thx-test-key-1' http://localhost:8080/api/products
```

An allowed request returns HTTP 200 and includes `X-RateLimit-Limit` and `X-RateLimit-Remaining`. A limited request returns HTTP 429 with `X-RateLimit-Remaining: 0` and `Retry-After` in seconds.

```http
HTTP/1.1 429 Too Many Requests
X-RateLimit-Remaining: 0
Retry-After: 1
Content-Type: application/json
```

The JSON error body includes `status`, `statusCode`, `clientId`, `message`, `remainingCapacity`, and `retryAfterSeconds`. Missing or invalid keys return HTTP 401.

`X-RateLimit-Remaining` is the number of whole requests available immediately after the current attempt. A successful request can therefore return zero if it consumed the last available token or newly expired window slot. The CLI burst table displays `NOW/LEFT` to show the available count before and after each attempt.

## Demo policy configuration

Only the two built-in demo clients can use this route. `GET` returns the runtime settings; `POST` changes them for the current gateway process. The values are in-memory and reset when the gateway restarts.

Token Bucket example:

```bash
curl -i -X POST http://localhost:8080/api/demo/policy \
  -H 'Content-Type: application/json' \
  -H 'X-API-Key: thx-test-key-1' \
  -d '{"capacity":10,"refillTokens":5,"refillIntervalSeconds":2}'
```

Fields: `capacity`, `refillTokens`, and `refillIntervalSeconds`; each must be positive.

Sliding Window example:

```bash
curl -i -X POST http://localhost:8080/api/demo/policy \
  -H 'Content-Type: application/json' \
  -H 'X-API-Key: thx-test-key-2' \
  -d '{"requestLimit":5,"windowSeconds":10}'
```

Fields: `requestLimit` and `windowSeconds`; each must be positive.

## Management request shapes

Create an API key:

```json
{"clientId": 1, "name": "Demo key"}
```

If the client does not exist, the key service also accepts `clientName` in place of `clientId`. The generated plaintext key is returned once; only its hash is persisted.

Create or update a policy:

```json
{
  "name": "Mobile demo",
  "algorithm": "SLIDING_WINDOW",
  "requestLimit": 5,
  "windowSeconds": 10,
  "enabled": true,
  "assignClientId": 2
}
```

For `TOKEN_BUCKET`, provide `requestLimit`, `refillTokens`, and `refillDurationMillis` instead of `windowSeconds`. Assign an existing policy using `POST /api/policies/{id}/assign` with `{"clientId": 2}`.

## Logs and analytics

`GET /api/logs` accepts `page`, `pageSize`, `search`, `status`, `endpoint`, and `algorithm` query parameters. `GET /api/analytics` returns request totals, allowed/blocked counts, active keys, algorithm statistics, endpoint usage, client usage, and request volume over time. These views use persisted MySQL data; they cannot show durable history when MySQL is unavailable.

## Common status codes

| Status | Meaning |
| --- | --- |
| 200 | Request succeeded |
| 201 | Resource created |
| 400 | Invalid input or identifier |
| 401 | Missing/invalid API key on protected routes |
| 403 | Valid key, but the endpoint is not available to that client |
| 404 | Resource not found |
| 405 | HTTP method is not supported for the route |
| 409 | Policy cannot be deleted while in use |
| 429 | Rate limit exceeded |
| 500 | Database or server operation failed |
