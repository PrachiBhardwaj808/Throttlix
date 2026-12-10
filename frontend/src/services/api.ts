import axios from 'axios'
import type {
  GatewayCallResult,
  GatewayEndpoint,
  HealthResponse,
  HttpMethod,
  RateLimitGatewayResponse,
} from '../types/throttlix'

const configuredBaseUrl = (import.meta.env.VITE_API_BASE_URL as string | undefined)?.trim() || 'http://localhost:8080'

// In Vite dev mode, relative /api requests use the dev proxy in vite.config.ts to avoid CORS issues.
const axiosBaseUrl = import.meta.env.DEV ? '' : configuredBaseUrl.replace(/\/+$/, '')

export const apiClient = axios.create({
  baseURL: axiosBaseUrl,
  timeout: 8000,
  validateStatus: () => true,
})

export function getConfiguredBackendUrl(): string {
  return configuredBaseUrl
}

export function maskApiKey(rawKey: string): string {
  const clean = rawKey.trim()
  if (!clean) return '[MISSING]'
  if (clean.length <= 6) return '***'
  return `${clean.slice(0, 4)}****${clean.slice(-2)}`
}

export const BACKEND_ENDPOINT_STATUS = {
  implemented: [
    { method: 'GET', path: '/api/health', description: 'Gateway & servlet health check' },
    { method: 'GET, POST', path: '/api/limit', description: 'Authenticate X-API-Key & evaluate rate limit policy' },
    { method: 'GET, POST', path: '/api/products', description: 'Gateway-protected mock products endpoint (GatewayServer)' },
    { method: 'GET, POST', path: '/api/users', description: 'Gateway-protected mock users endpoint (GatewayServer)' },
  ],
  notImplemented: [
    { method: 'GET, POST, DELETE', path: '/api/keys', reason: 'ApiKeyDAO exists in Java/JDBC, but no HTTP servlet/handler exposes it yet.' },
    { method: 'GET, POST, PATCH', path: '/api/clients', reason: 'ClientDAO exists in Java/JDBC, but no HTTP servlet/handler exposes it yet.' },
    { method: 'GET, POST, PUT, DELETE', path: '/api/policies', reason: 'RateLimitPolicyDAO exists in Java/JDBC, but no HTTP servlet/handler exposes it yet.' },
    { method: 'GET', path: '/api/logs', reason: 'No request_logs table or HTTP log query endpoint is implemented in the backend.' },
    { method: 'GET', path: '/api/analytics', reason: 'No aggregated analytics HTTP endpoint is implemented in the backend.' },
  ],
}

export async function fetchHealthStatus(): Promise<{
  ok: boolean
  statusCode: number
  latencyMs: number
  data: HealthResponse | null
  error: string | null
}> {
  const start = performance.now()
  try {
    const response = await apiClient.get<HealthResponse>('/api/health')
    const latencyMs = Math.round(performance.now() - start)
    const ok = response.status >= 200 && response.status < 300 && response.data?.status === 'UP'
    return {
      ok,
      statusCode: response.status,
      latencyMs,
      data: response.data ?? null,
      error: ok ? null : `Unexpected health response (HTTP ${response.status})`,
    }
  } catch (err) {
    const latencyMs = Math.round(performance.now() - start)
    const message = axios.isAxiosError(err) ? err.message : 'Unable to reach backend server'
    return {
      ok: false,
      statusCode: 0,
      latencyMs,
      data: null,
      error: message,
    }
  }
}

export async function sendGatewayRequest(params: {
  endpoint: GatewayEndpoint
  method: HttpMethod
  apiKey: string
}): Promise<GatewayCallResult> {
  const start = performance.now()
  const timestamp = new Date().toISOString()
  const id = `req-${Date.now()}-${Math.random().toString(36).slice(2, 7)}`
  const cleanKey = params.apiKey.trim()

  try {
    const response = await apiClient.request<RateLimitGatewayResponse>({
      url: params.endpoint,
      method: params.method,
      headers: cleanKey ? { 'X-API-Key': cleanKey } : {},
    })

    const latencyMs = Math.max(1, Math.round(performance.now() - start))
    const body = response.data && typeof response.data === 'object' ? response.data : null

    const headerLimit = response.headers['x-ratelimit-limit']
    const headerRemaining = response.headers['x-ratelimit-remaining']
    const headerRetryAfter = response.headers['retry-after']

    const limit =
      typeof body?.limit === 'number'
        ? body.limit
        : headerLimit !== undefined
          ? Number(headerLimit)
          : null

    const remainingCapacity =
      typeof body?.remainingCapacity === 'number'
        ? body.remainingCapacity
        : headerRemaining !== undefined
          ? Number(headerRemaining)
          : null

    const retryAfterSeconds =
      typeof body?.retryAfterSeconds === 'number'
        ? body.retryAfterSeconds
        : headerRetryAfter !== undefined
          ? Number(headerRetryAfter)
          : null

    const allowed = response.status === 200 && body?.status === 'ALLOWED'

    let statusLabel = body?.status ?? `HTTP_${response.status}`
    let message = body?.message ?? ''
    if (!message) {
      if (response.status === 200) message = 'Request allowed by gateway'
      else if (response.status === 401) message = 'Unauthorized: invalid or missing X-API-Key'
      else if (response.status === 403) message = 'Forbidden: access denied by gateway'
      else if (response.status === 429) message = 'Rate limit exceeded (HTTP 429)'
      else message = `Gateway responded with HTTP ${response.status}`
    }

    return {
      id,
      timestamp,
      method: params.method,
      endpoint: params.endpoint,
      maskedKey: maskApiKey(cleanKey),
      statusCode: response.status,
      statusLabel,
      allowed,
      clientId: body?.clientId ?? null,
      algorithm: body?.algorithm ?? null,
      limit: Number.isFinite(limit) ? limit : null,
      remainingCapacity: Number.isFinite(remainingCapacity) ? remainingCapacity : null,
      retryAfterSeconds: Number.isFinite(retryAfterSeconds) ? retryAfterSeconds : null,
      latencyMs,
      message,
      rawBody: body,
    }
  } catch (err) {
    const latencyMs = Math.max(1, Math.round(performance.now() - start))
    const message = axios.isAxiosError(err) ? err.message : 'Network error communicating with backend'
    return {
      id,
      timestamp,
      method: params.method,
      endpoint: params.endpoint,
      maskedKey: maskApiKey(cleanKey),
      statusCode: 0,
      statusLabel: 'NETWORK_ERROR',
      allowed: false,
      clientId: null,
      algorithm: null,
      limit: null,
      remainingCapacity: null,
      retryAfterSeconds: null,
      latencyMs,
      message,
      rawBody: null,
    }
  }
}
