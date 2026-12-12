import React, { createContext, useCallback, useContext, useEffect, useRef, useState } from 'react'
import { fetchAnalytics, fetchHealthStatus, fetchLogs } from '../services/api'
import type {
  DashboardAnalyticsResponse,
  HealthResponse,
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
  lastUpdatedAt: string | null
  refreshDashboard: (silent?: boolean) => Promise<void>
  toasts: ToastMessage[]
  addToast: (toast: Omit<ToastMessage, 'id'>) => void
  dismissToast: (id: string) => void
}

const POLL_INTERVAL_MS = 3000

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
  const [analytics, setAnalytics] = useState<DashboardAnalyticsResponse | null>(null)
  const [recentLogs, setRecentLogs] = useState<RequestLogRecord[]>([])
  const [dashboardLoading, setDashboardLoading] = useState<boolean>(true)
  const [dashboardError, setDashboardError] = useState<string | null>(null)
  const [lastUpdatedAt, setLastUpdatedAt] = useState<string | null>(null)
  const [toasts, setToasts] = useState<ToastMessage[]>([])
  const pollingInFlightRef = useRef<boolean>(false)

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

  const refreshDashboard = useCallback(async (silent = false) => {
    if (silent && pollingInFlightRef.current) {
      return
    }
    pollingInFlightRef.current = true
    if (!silent) {
      setDashboardLoading(true)
    }
    try {
      const [statsData, logsData] = await Promise.all([
        fetchAnalytics(),
        fetchLogs({ page: 1, pageSize: 8 }),
      ])
      setAnalytics(statsData)
      setRecentLogs(logsData.logs)
      setDashboardError(null)
      setLastUpdatedAt(new Date().toISOString())
    } catch (err) {
      setDashboardError(err instanceof Error ? err.message : 'Failed to load backend analytics')
    } finally {
      pollingInFlightRef.current = false
      if (!silent) {
        setDashboardLoading(false)
      }
    }
  }, [])

  useEffect(() => {
    void refreshHealth()
    void refreshDashboard(false)
    const healthTimer = window.setInterval(() => {
      void refreshHealth()
    }, 15000)
    const dashboardTimer = window.setInterval(() => {
      void refreshDashboard(true)
    }, POLL_INTERVAL_MS)
    return () => {
      window.clearInterval(healthTimer)
      window.clearInterval(dashboardTimer)
    }
  }, [refreshHealth, refreshDashboard])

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
        lastUpdatedAt,
        refreshDashboard,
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
