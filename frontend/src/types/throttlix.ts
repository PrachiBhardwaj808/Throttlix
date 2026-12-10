export type AlgorithmType = 'TOKEN_BUCKET' | 'SLIDING_WINDOW'

export type NavPage = 'dashboard' | 'api-keys' | 'policies' | 'traffic-logs' | 'analytics'

export type GatewayEndpoint = '/api/limit' | '/api/products' | '/api/users'

export type HttpMethod = 'GET' | 'POST'

export interface HealthResponse {
  status: string
  application: string
  message?: string
  requestId?: string
  timestamp?: string
}

export interface RateLimitGatewayResponse {
  status: 'ALLOWED' | 'REJECTED' | 'UNAUTHORIZED' | 'BAD_REQUEST' | 'METHOD_NOT_ALLOWED' | 'ERROR'
  statusCode?: number
  requestId?: string
  clientId?: string
  endpoint?: string
  algorithm?: AlgorithmType
  limit?: number
  remainingCapacity?: number
  retryAfterMs?: number
  retryAfterSeconds?: number
  message?: string
  data?: unknown
}

export interface GatewayCallResult {
  id: string
  timestamp: string
  method: HttpMethod
  endpoint: GatewayEndpoint
  maskedKey: string
  statusCode: number
  statusLabel: string
  allowed: boolean
  clientId: string | null
  algorithm: AlgorithmType | null
  limit: number | null
  remainingCapacity: number | null
  retryAfterSeconds: number | null
  latencyMs: number
  message: string
  rawBody: RateLimitGatewayResponse | null
}

export interface ObservedKeyEntry {
  id: string
  label: string
  maskedKey: string
  rawKey?: string
  clientId: string | null
  algorithm: AlgorithmType | null
  limit: number | null
  status: 'ACTIVE' | 'INVALID_OR_REVOKED' | 'UNKNOWN'
  lastCheckedAt: string
  lastHttpStatus: number
}

export interface ObservedPolicyEntry {
  clientId: string
  algorithm: AlgorithmType
  limit: number
  lastRemaining: number | null
  lastSeenAt: string
  source: 'Backend Gateway Response'
}

export interface ToastMessage {
  id: string
  type: 'success' | 'error' | 'warning' | 'info'
  title: string
  description?: string
}
