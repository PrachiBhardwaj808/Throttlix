import React, { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react'
import { fetchHealthStatus, maskApiKey, sendGatewayRequest } from '../services/api'
import type {
  GatewayCallResult,
  GatewayEndpoint,
  HealthResponse,
  HttpMethod,
  ObservedKeyEntry,
  ObservedPolicyEntry,
  ToastMessage,
} from '../types/throttlix'

const LOGS_STORAGE_KEY = 'throttlix_real_traffic_logs_v1'
const KEYS_STORAGE_KEY = 'throttlix_observed_keys_v1'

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
  trafficLogs: GatewayCallResult[]
  observedKeys: ObservedKeyEntry[]
  observedPolicies: ObservedPolicyEntry[]
  requestLoading: boolean
  executeGatewayCall: (params: {
    endpoint: GatewayEndpoint
    method: HttpMethod
    apiKey: string
    label?: string
    silentToast?: boolean
  }) => Promise<GatewayCallResult>
  removeObservedKey: (id: string) => void
  clearTelemetry: () => void
  toasts: ToastMessage[]
  addToast: (toast: Omit<ToastMessage, 'id'>) => void
  dismissToast: (id: string) => void
}

const TelemetryContext = createContext<TelemetryContextValue | null>(null)

function loadFromStorage<T>(key: string, fallback: T): T {
  try {
    const raw = localStorage.getItem(key)
    if (!raw) return fallback
    return JSON.parse(raw) as T
  } catch {
    return fallback
  }
}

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
  const [trafficLogs, setTrafficLogs] = useState<GatewayCallResult[]>(() =>
    loadFromStorage<GatewayCallResult[]>(LOGS_STORAGE_KEY, [])
  )
  const [observedKeys, setObservedKeys] = useState<ObservedKeyEntry[]>(() =>
    loadFromStorage<ObservedKeyEntry[]>(KEYS_STORAGE_KEY, [])
  )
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

  useEffect(() => {
    void refreshHealth()
    const timer = window.setInterval(() => {
      void refreshHealth()
    }, 30000)
    return () => window.clearInterval(timer)
  }, [refreshHealth])

  useEffect(() => {
    try {
      localStorage.setItem(LOGS_STORAGE_KEY, JSON.stringify(trafficLogs.slice(0, 500)))
    } catch {
      // Ignore storage quota errors
    }
  }, [trafficLogs])

  useEffect(() => {
    try {
      localStorage.setItem(KEYS_STORAGE_KEY, JSON.stringify(observedKeys))
    } catch {
      // Ignore storage quota errors
    }
  }, [observedKeys])

  const executeGatewayCall = useCallback(
    async (params: {
      endpoint: GatewayEndpoint
      method: HttpMethod
      apiKey: string
      label?: string
      silentToast?: boolean
    }): Promise<GatewayCallResult> => {
      setRequestLoading(true)
      const result = await sendGatewayRequest({
        endpoint: params.endpoint,
        method: params.method,
        apiKey: params.apiKey,
      })
      setRequestLoading(false)

      setTrafficLogs((prev) => [result, ...prev].slice(0, 500))

      const cleanKey = params.apiKey.trim()
      if (cleanKey && result.statusCode !== 0) {
        const masked = maskApiKey(cleanKey)
        const keyStatus: ObservedKeyEntry['status'] =
          result.statusCode === 200 || result.statusCode === 429
            ? 'ACTIVE'
            : result.statusCode === 401 || result.statusCode === 403
              ? 'INVALID_OR_REVOKED'
              : 'UNKNOWN'

        setObservedKeys((prev) => {
          const existingIndex = prev.findIndex((k) => k.maskedKey === masked && (k.clientId === result.clientId || !k.clientId))
          const nextEntry: ObservedKeyEntry = {
            id: existingIndex >= 0 ? prev[existingIndex].id : `key-${Date.now()}-${Math.random().toString(36).slice(2, 6)}`,
            label: params.label?.trim() || (existingIndex >= 0 ? prev[existingIndex].label : result.clientId || 'Probed API Key'),
            maskedKey: masked,
            rawKey: cleanKey,
            clientId: result.clientId ?? (existingIndex >= 0 ? prev[existingIndex].clientId : null),
            algorithm: result.algorithm ?? (existingIndex >= 0 ? prev[existingIndex].algorithm : null),
            limit: result.limit ?? (existingIndex >= 0 ? prev[existingIndex].limit : null),
            status: keyStatus,
            lastCheckedAt: result.timestamp,
            lastHttpStatus: result.statusCode,
          }
          if (existingIndex >= 0) {
            const copy = [...prev]
            copy[existingIndex] = nextEntry
            return copy
          }
          return [nextEntry, ...prev]
        })
      }

      if (!params.silentToast) {
        if (result.statusCode === 200) {
          addToast({
            type: 'success',
            title: `200 OK — ${result.endpoint}`,
            description: `Allowed for ${result.clientId ?? 'client'} (${result.remainingCapacity ?? '—'} remaining, ${result.latencyMs} ms)`,
          })
        } else if (result.statusCode === 429) {
          addToast({
            type: 'warning',
            title: `429 Too Many Requests — ${result.endpoint}`,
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

      return result
    },
    [addToast]
  )

  const removeObservedKey = useCallback(
    (id: string) => {
      setObservedKeys((prev) => prev.filter((k) => k.id !== id))
      addToast({
        type: 'info',
        title: 'Key removed from local view',
        description: 'Note: Server-side revocation requires a backend DELETE /api/keys endpoint.',
      })
    },
    [addToast]
  )

  const clearTelemetry = useCallback(() => {
    setTrafficLogs([])
    localStorage.removeItem(LOGS_STORAGE_KEY)
    addToast({
      type: 'info',
      title: 'Session traffic logs cleared',
    })
  }, [addToast])

  const observedPolicies = useMemo<ObservedPolicyEntry[]>(() => {
    const byClient = new Map<string, ObservedPolicyEntry>()
    for (const log of trafficLogs) {
      if (log.clientId && log.algorithm && log.limit !== null) {
        if (!byClient.has(log.clientId)) {
          byClient.set(log.clientId, {
            clientId: log.clientId,
            algorithm: log.algorithm,
            limit: log.limit,
            lastRemaining: log.remainingCapacity,
            lastSeenAt: log.timestamp,
            source: 'Backend Gateway Response',
          })
        }
      }
    }
    return Array.from(byClient.values())
  }, [trafficLogs])

  return (
    <TelemetryContext.Provider
      value={{
        health,
        healthLoading,
        refreshHealth,
        trafficLogs,
        observedKeys,
        observedPolicies,
        requestLoading,
        executeGatewayCall,
        removeObservedKey,
        clearTelemetry,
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
