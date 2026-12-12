import React, { createContext, useCallback, useContext, useEffect, useState } from 'react'
import { fetchAnalytics, fetchHealthStatus, fetchLogs, sendGatewayRequest } from '../services/api'
import type {
  DashboardAnalyticsResponse,
  GatewayCallResult,
  GatewayEndpoint,
  HealthResponse,
  HttpMethod,
  RequestLogRecord,
  ToastMessage,
} from '../types/throttlix'

interface HealthState {
  ok: boolean
  statusCode: number
  latencyMs: number | null
  data: HealthResponse | null
  error: string | null
  checkedAt: string | null
}

interface TelemetryContextValue {
  health: HealthState
  healthLoading: boolean
  refreshHealth: () => Promise<void>
  analytics: DashboardAnalyticsResponse | null
  recentLogs: RequestLogRecord[]
  dashboardLoading: boolean
  dashboardError: string | null
  refreshDashboard: () => Promise<void>
  requestLoading: boolean
  executeGatewayCall: (params: {
    endpoint: GatewayEndpoint
    method: HttpMethod
    apiKey: string
    silentToast?: boolean
  }) => Promise<GatewayCallResult>
  toasts: ToastMessage[]
  addToast: (toast: Omit<ToastMessage, 'id'>) => void
  dismissToast: (id: string) => void
}

const TelemetryContext = createContext<TelemetryContextValue | null>(null)

export const TelemetryProvider: React.FC<{ children: React.ReactNode }> = ({ children }) => {
  const [health, setHealth] = useState<HealthState>({
    ok: false,
    statusCode: 0,
    latencyMs: null,
    data: null,
    error: null,
    checkedAt: null,
  })
  const [healthLoading, setHealthLoading] = useState<boolean>(true)
  const [requestLoading, setRequestLoading] = useState<boolean>(false)
  const [analytics, setAnalytics] = useState<DashboardAnalyticsResponse | null>(null)
  const [recentLogs, setRecentLogs] = useState<RequestLogRecord[]>([])
  const [dashboardLoading, setDashboardLoading] = useState<boolean>(true)
  const [dashboardError, setDashboardError] = useState<string | null>(null)
  const [toasts, setToasts] = useState<ToastMessage[]>([])

  const dismissToast = useCallback((id: string) => {
    setToasts((prev) => prev.filter((t) => t.id !== id))
  }, [])

  const addToast = useCallback(
    (toast: Omit<ToastMessage, 'id'>) => {
      const id = `toast-${Date.now()}-${Math.random().toString(36).slice(2, 6)}`
      setToasts((prev) => [...prev.slice(-4), { ...toast, id }])
      window.setTimeout(() => {
        dismissToast(id)
      }, 4500)
    },
    [dismissToast]
  )

  const refreshHealth = useCallback(async () => {
    setHealthLoading(true)
    const result = await fetchHealthStatus()
    setHealth({
      ok: result.ok,
      statusCode: result.statusCode,
      latencyMs: result.latencyMs,
      data: result.data,
      error: result.error,
      checkedAt: new Date().toISOString(),
    })
    setHealthLoading(false)
  }, [])

  const refreshDashboard = useCallback(async () => {
    setDashboardLoading(true)
    try {
      const [statsData, logsData] = await Promise.all([
        fetchAnalytics(),
        fetchLogs({ page: 1, pageSize: 8 }),
      ])
      setAnalytics(statsData)
      setRecentLogs(logsData.logs)
      setDashboardError(null)
    } catch (err) {
      setDashboardError(err instanceof Error ? err.message : 'Failed to load backend analytics')
    } finally {
      setDashboardLoading(false)
    }
  }, [])

  useEffect(() => {
    void refreshHealth()
    void refreshDashboard()
    const timer = window.setInterval(() => {
      void refreshHealth()
    }, 30000)
    return () => window.clearInterval(timer)
  }, [refreshHealth, refreshDashboard])

  const executeGatewayCall = useCallback(
    async (params: {
      endpoint: GatewayEndpoint
      method: HttpMethod
      apiKey: string
      silentToast?: boolean
    }): Promise<GatewayCallResult> => {
      setRequestLoading(true)
      const result = await sendGatewayRequest({
        endpoint: params.endpoint,
        method: params.method,
        apiKey: params.apiKey,
      })
      setRequestLoading(false)

      if (!params.silentToast) {
        if (result.statusCode === 200) {
          addToast({
            type: 'success',
            title: `200 OK — ${params.endpoint}`,
            description: `Allowed for ${result.clientId ?? 'client'} (${result.remainingCapacity ?? '—'} remaining, ${result.latencyMs} ms)`,
          })
        } else if (result.statusCode === 429) {
          addToast({
            type: 'warning',
            title: `429 Too Many Requests — ${params.endpoint}`,
            description: `${result.message}${result.retryAfterSeconds ? ` (Retry-After: ${result.retryAfterSeconds}s)` : ''}`,
          })
        } else if (result.statusCode === 401 || result.statusCode === 403) {
          addToast({
            type: 'error',
            title: `HTTP ${result.statusCode} — Authentication Failed`,
            description: result.message,
          })
        } else if (result.statusCode === 0) {
          addToast({
            type: 'error',
            title: 'Backend Unreachable',
            description: result.message,
          })
        } else {
          addToast({
            type: 'error',
            title: `HTTP ${result.statusCode} — ${result.statusLabel}`,
            description: result.message,
          })
        }
      }

      if (!params.silentToast) {
        void refreshDashboard()
      }

      return result
    },
    [addToast, refreshDashboard]
  )

  return (
    <TelemetryContext.Provider
      value={{
        health,
        healthLoading,
        refreshHealth,
        analytics,
        recentLogs,
        dashboardLoading,
        dashboardError,
        refreshDashboard,
        requestLoading,
        executeGatewayCall,
        toasts,
        addToast,
        dismissToast,
      }}
    >
      {children}
    </TelemetryContext.Provider>
  )
}

export function useTelemetry(): TelemetryContextValue {
  const ctx = useContext(TelemetryContext)
  if (!ctx) {
    throw new Error('useTelemetry must be used within a TelemetryProvider')
  }
  return ctx
}
