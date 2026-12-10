import React, { useState } from 'react'
import { useTelemetry } from '../context/TelemetryContext'
import type { GatewayEndpoint, HttpMethod } from '../types/throttlix'

export const GatewayRequestRunner: React.FC = () => {
  const { executeGatewayCall, requestLoading } = useTelemetry()
  const [endpoint, setEndpoint] = useState<GatewayEndpoint>('/api/limit')
  const [method, setMethod] = useState<HttpMethod>('GET')
  const [apiKey, setApiKey] = useState<string>('thx-test-key-1')
  const [burstRunning, setBurstRunning] = useState<boolean>(false)

  const handleSendSingle = async (e: React.FormEvent) => {
    e.preventDefault()
    await executeGatewayCall({ endpoint, method, apiKey })
  }

  const handleSendBurst = async () => {
    setBurstRunning(true)
    for (let i = 0; i < 6; i++) {
      await executeGatewayCall({
        endpoint,
        method,
        apiKey,
        silentToast: i < 5,
      })
    }
    setBurstRunning(false)
  }

  return (
    <div className="bg-white border border-[#E2E8F0] rounded-lg p-4 shadow-xs">
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-2 mb-3">
        <div>
          <h2 className="text-sm font-semibold text-[#1E293B]">Live Gateway Request Runner</h2>
          <p className="text-xs text-[#64748B]">
            Send real HTTP requests to the backend gateway and capture live telemetry.
          </p>
        </div>
        <div className="flex items-center gap-1.5 text-xs">
          <span className="text-[#64748B]">Dev keys:</span>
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
    </div>
  )
}
