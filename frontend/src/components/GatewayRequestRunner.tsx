import React, { useState } from 'react'
import { useTelemetry } from '../context/TelemetryContext'
import type { GatewayCallResult, GatewayEndpoint, HttpMethod } from '../types/throttlix'
import { StatusBadge, httpStatusVariant } from './ui/StatusBadge'

export const GatewayRequestRunner: React.FC = () => {
  const { executeGatewayCall, requestLoading } = useTelemetry()
  const [endpoint, setEndpoint] = useState<GatewayEndpoint>('/api/limit')
  const [method, setMethod] = useState<HttpMethod>('GET')
  const [apiKey, setApiKey] = useState<string>('thx-test-key-1')
  const [burstRunning, setBurstRunning] = useState<boolean>(false)
  const [lastResult, setLastResult] = useState<GatewayCallResult | null>(null)

  const handleSendSingle = async (e: React.FormEvent) => {
    e.preventDefault()
    const res = await executeGatewayCall({ endpoint, method, apiKey })
    setLastResult(res)
  }

  const handleSendBurst = async () => {
    setBurstRunning(true)
    let latest: GatewayCallResult | null = null
    for (let i = 0; i < 6; i++) {
      latest = await executeGatewayCall({
        endpoint,
        method,
        apiKey,
        silentToast: i < 5,
      })
    }
    if (latest) setLastResult(latest)
    setBurstRunning(false)
  }

  return (
    <div className="bg-white border border-[#E2E8F0] rounded-lg p-4 shadow-xs space-y-3">
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-2">
        <div>
          <h2 className="text-sm font-semibold text-[#1E293B]">API Playground (Live Gateway Runner)</h2>
          <p className="text-xs text-[#64748B]">
            Send real HTTP requests to the backend gateway and inspect status, headers, latency, and JSON payload.
          </p>
        </div>
        <div className="flex items-center gap-1.5 text-xs">
          <span className="text-[#64748B]">Demo keys:</span>
          <button
            type="button"
            onClick={() => setApiKey('thx-test-key-1')}
            className="px-2 py-0.5 rounded bg-[#EFF6FF] text-[#3B82F6] hover:bg-blue-100 font-mono"
          >
            thx-test-key-1 (TB)
          </button>
          <button
            type="button"
            onClick={() => setApiKey('thx-test-key-2')}
            className="px-2 py-0.5 rounded bg-[#EFF6FF] text-[#3B82F6] hover:bg-blue-100 font-mono"
          >
            thx-test-key-2 (SW)
          </button>
        </div>
      </div>

      <form onSubmit={handleSendSingle} className="grid grid-cols-1 md:grid-cols-12 gap-2.5">
        <div className="md:col-span-2">
          <label className="block text-xs font-medium text-[#64748B] mb-1">Method</label>
          <select
            value={method}
            onChange={(e) => setMethod(e.target.value as HttpMethod)}
            className="w-full h-9 px-2.5 text-sm bg-white border border-[#E2E8F0] rounded-md text-[#1E293B] focus:outline-none focus:border-[#3B82F6]"
          >
            <option value="GET">GET</option>
            <option value="POST">POST</option>
          </select>
        </div>

        <div className="md:col-span-3">
          <label className="block text-xs font-medium text-[#64748B] mb-1">Endpoint</label>
          <select
            value={endpoint}
            onChange={(e) => setEndpoint(e.target.value as GatewayEndpoint)}
            className="w-full h-9 px-2.5 text-sm bg-white border border-[#E2E8F0] rounded-md text-[#1E293B] focus:outline-none focus:border-[#3B82F6]"
          >
            <option value="/api/limit">/api/limit</option>
            <option value="/api/products">/api/products</option>
            <option value="/api/users">/api/users</option>
          </select>
        </div>

        <div className="md:col-span-4">
          <label className="block text-xs font-medium text-[#64748B] mb-1">X-API-Key Header</label>
          <input
            type="text"
            value={apiKey}
            onChange={(e) => setApiKey(e.target.value)}
            placeholder="Enter API key (e.g. thx-test-key-1)"
            className="w-full h-9 px-3 text-sm font-mono bg-white border border-[#E2E8F0] rounded-md text-[#1E293B] focus:outline-none focus:border-[#3B82F6]"
          />
        </div>

        <div className="md:col-span-3 flex items-end gap-2">
          <button
            type="submit"
            disabled={requestLoading || burstRunning}
            className="flex-1 h-9 px-3 text-sm font-medium text-white bg-[#3B82F6] rounded-md hover:bg-blue-600 disabled:opacity-50"
          >
            {requestLoading ? 'Sending...' : 'Send Request'}
          </button>
          <button
            type="button"
            onClick={() => void handleSendBurst()}
            disabled={requestLoading || burstRunning}
            className="h-9 px-3 text-sm font-medium text-[#3B82F6] bg-[#EFF6FF] border border-blue-200 rounded-md hover:bg-blue-100 disabled:opacity-50"
            title="Send 6 rapid requests to test rate limiting"
          >
            {burstRunning ? 'Running...' : 'Burst ×6'}
          </button>
        </div>
      </form>

      {lastResult && (
        <div className="bg-[#F8FAFC] border border-[#E2E8F0] rounded-md p-3 space-y-2">
          <div className="flex flex-wrap items-center justify-between gap-2 text-xs">
            <div className="flex flex-wrap items-center gap-2">
              <StatusBadge variant={httpStatusVariant(lastResult.statusCode)}>
                HTTP {lastResult.statusCode === 0 ? 'ERR' : lastResult.statusCode}
              </StatusBadge>
              <span className="font-medium text-[#1E293B]">{lastResult.statusLabel}</span>
              <span className="text-[#64748B]">Latency: {lastResult.latencyMs} ms</span>
            </div>
            <div className="flex flex-wrap items-center gap-2 font-mono text-[11px] text-[#64748B]">
              {Object.entries(lastResult.headers).map(([k, v]) => (
                <span key={k} className="px-2 py-0.5 bg-white border border-[#E2E8F0] rounded">
                  {k}: {v}
                </span>
              ))}
            </div>
          </div>

          <pre className="text-[11px] font-mono bg-white border border-[#E2E8F0] rounded p-2.5 overflow-x-auto text-[#1E293B] max-h-40">
            {JSON.stringify(lastResult.rawBody ?? { message: lastResult.message }, null, 2)}
          </pre>
        </div>
      )}
    </div>
  )
}
