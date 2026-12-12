import axios from 'axios'
import type {
  ApiKeyRecord,
  ClientRecord,
  DashboardAnalyticsResponse,
  GeneratedApiKeyResponse,
  HealthResponse,
  PagedLogsResponse,
  PolicyPayload,
  PolicyRecord,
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

function extractErrorMessage(data: unknown, statusCode: number): string {
  if (data && typeof data === 'object' && 'message' in data && typeof (data as { message?: unknown }).message === 'string') {
    return (data as { message: string }).message
  }
  return `Request failed with HTTP ${statusCode}`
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

export async function fetchClients(): Promise<ClientRecord[]> {
  const res = await apiClient.get<{ clients?: ClientRecord[] }>('/api/clients')
  if (res.status < 200 || res.status >= 300) {
    throw new Error(extractErrorMessage(res.data, res.status))
  }
  return res.data?.clients ?? []
}

export async function fetchApiKeys(): Promise<ApiKeyRecord[]> {
  const res = await apiClient.get<{ keys?: ApiKeyRecord[] }>('/api/keys')
  if (res.status < 200 || res.status >= 300) {
    throw new Error(extractErrorMessage(res.data, res.status))
  }
  return res.data?.keys ?? []
}

export async function generateApiKey(payload: { clientId: number; name: string }): Promise<GeneratedApiKeyResponse> {
  const res = await apiClient.post<GeneratedApiKeyResponse>('/api/keys', payload)
  if (res.status < 200 || res.status >= 300) {
    throw new Error(extractErrorMessage(res.data, res.status))
  }
  return res.data
}

export async function revokeApiKey(apiKeyId: number): Promise<void> {
  const res = await apiClient.delete(`/api/keys/${apiKeyId}`)
  if (res.status < 200 || res.status >= 300) {
    throw new Error(extractErrorMessage(res.data, res.status))
  }
}

export async function fetchPolicies(): Promise<PolicyRecord[]> {
  const res = await apiClient.get<{ policies?: PolicyRecord[] }>('/api/policies')
  if (res.status < 200 || res.status >= 300) {
    throw new Error(extractErrorMessage(res.data, res.status))
  }
  return res.data?.policies ?? []
}

export async function createPolicy(payload: PolicyPayload): Promise<PolicyRecord> {
  const res = await apiClient.post<{ policy: PolicyRecord }>('/api/policies', payload)
  if (res.status < 200 || res.status >= 300) {
    throw new Error(extractErrorMessage(res.data, res.status))
  }
  return res.data.policy
}

export async function updatePolicy(policyId: number, payload: PolicyPayload): Promise<PolicyRecord> {
  const res = await apiClient.put<{ policy: PolicyRecord }>(`/api/policies/${policyId}`, payload)
  if (res.status < 200 || res.status >= 300) {
    throw new Error(extractErrorMessage(res.data, res.status))
  }
  return res.data.policy
}

export async function deletePolicy(policyId: number): Promise<void> {
  const res = await apiClient.delete(`/api/policies/${policyId}`)
  if (res.status < 200 || res.status >= 300) {
    throw new Error(extractErrorMessage(res.data, res.status))
  }
}

export async function assignPolicy(policyId: number, clientId: number): Promise<PolicyRecord> {
  const res = await apiClient.post<{ policy: PolicyRecord }>(`/api/policies/${policyId}/assign`, { clientId })
  if (res.status < 200 || res.status >= 300) {
    throw new Error(extractErrorMessage(res.data, res.status))
  }
  return res.data.policy
}

export async function fetchLogs(params: {
  search?: string
  status?: string
  endpoint?: string
  algorithm?: string
  page?: number
  pageSize?: number
}): Promise<PagedLogsResponse> {
  const res = await apiClient.get<PagedLogsResponse>('/api/logs', { params })
  if (res.status < 200 || res.status >= 300) {
    throw new Error(extractErrorMessage(res.data, res.status))
  }
  return {
    totalCount: res.data?.totalCount ?? 0,
    page: res.data?.page ?? 1,
    pageSize: res.data?.pageSize ?? 10,
    logs: res.data?.logs ?? [],
  }
}

export async function fetchAnalytics(): Promise<DashboardAnalyticsResponse> {
  const res = await apiClient.get<DashboardAnalyticsResponse>('/api/analytics')
  if (res.status < 200 || res.status >= 300) {
    throw new Error(extractErrorMessage(res.data, res.status))
  }
  return {
    totalRequests: res.data?.totalRequests ?? 0,
    successfulRequests: res.data?.successfulRequests ?? 0,
    blockedRequests: res.data?.blockedRequests ?? 0,
    activeApiKeys: res.data?.activeApiKeys ?? 0,
    algorithmStats: res.data?.algorithmStats ?? [],
    topEndpoints: res.data?.topEndpoints ?? [],
    clientUsage: res.data?.clientUsage ?? [],
    volumeOverTime: res.data?.volumeOverTime ?? [],
  }
}
