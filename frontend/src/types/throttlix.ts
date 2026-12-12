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
  headers: Record<string, string>
  rawBody: RateLimitGatewayResponse | null
}

export interface ClientRecord {
  clientId: number
  name: string
  active: boolean
  createdAt: string
}

export interface ApiKeyRecord {
  apiKeyId: number
  clientId: number
  clientName: string
  name: string
  active: boolean
  createdAt: string
  revokedAt: string | null
}

export interface GeneratedApiKeyResponse {
  apiKeyId: number
  clientId: number
  clientName: string
  name: string
  rawKey: string
  active: boolean
  createdAt: string
  message: string
}

export interface PolicyRecord {
  policyId: number
  name: string
  algorithm: AlgorithmType
  requestLimit: number
  windowSeconds: number
  refillTokens: number | null
  refillDurationMillis: number | null
  enabled: boolean
  createdAt: string
  assignedClients: string[]
}

export interface PolicyPayload {
  name: string
  algorithm: AlgorithmType
  requestLimit: number
  windowSeconds?: number
  refillTokens?: number
  refillDurationMillis?: number
  enabled: boolean
  assignClientId?: number
}

export interface RequestLogRecord {
  logId: number
  requestId: string | null
  clientId: number | null
  clientName: string | null
  apiKeyId: number | null
  apiKeyName: string | null
  endpoint: string
  httpMethod: string
  statusCode: number
  algorithm: string | null
  allowed: boolean
  latencyMs: number
  requestedAt: string
}

export interface PagedLogsResponse {
  totalCount: number
  page: number
  pageSize: number
  logs: RequestLogRecord[]
}

export interface DashboardAnalyticsResponse {
  totalRequests: number
  successfulRequests: number
  blockedRequests: number
  activeApiKeys: number
  algorithmStats: { algorithm: string; total: number; allowed: number; rejected: number }[]
  topEndpoints: { endpoint: string; total: number; allowed: number; rejected: number }[]
  clientUsage: { client: string; total: number; allowed: number; rejected: number }[]
  volumeOverTime: { time: string; total: number; allowed: number; rejected: number; avgLatency: number }[]
}

export interface ToastMessage {
  id: string
  type: 'success' | 'error' | 'warning' | 'info'
  title: string
  description?: string
}
