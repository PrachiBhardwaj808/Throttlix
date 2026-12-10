import React, { useState } from 'react'
import { BackendGapBanner } from '../components/ui/BackendGapBanner'
import { StatusBadge } from '../components/ui/StatusBadge'
import { useTelemetry } from '../context/TelemetryContext'
import type { AlgorithmType } from '../types/throttlix'

export const PoliciesPage: React.FC = () => {
  const { observedPolicies } = useTelemetry()
  const [clientId, setClientId] = useState('')
  const [algorithm, setAlgorithm] = useState<AlgorithmType>('TOKEN_BUCKET')
  const [capacity, setCapacity] = useState('10')
  const [refillTokens, setRefillTokens] = useState('5')
  const [refillUnit, setRefillUnit] = useState<'ms' | 's'>('s')
  const [refillInterval, setRefillInterval] = useState('1')
  const [maxRequests, setMaxRequests] = useState('5')
  const [windowSeconds, setWindowSeconds] = useState('10')

  return (
    <div className="space-y-5">
      <BackendGapBanner
        title="Backend Policy CRUD Endpoints Not Implemented"
        missingEndpoints={['GET /api/policies', 'POST /api/policies', 'PUT /api/policies/{id}', 'DELETE /api/policies/{id}']}
        details="RateLimitPolicyDAO supports creating, updating, and assigning policies in MySQL, but no HTTP endpoint exposes policy management yet. Active policies observed from live /api/limit responses are listed below."
      />

      <div className="grid grid-cols-1 lg:grid-cols-3 gap-4">
        <div className="bg-white border border-[#E2E8F0] rounded-lg p-4 shadow-xs">
          <h2 className="text-sm font-semibold text-[#1E293B]">Policy Configuration Schema</h2>
          <p className="text-xs text-[#64748B] mt-1 mb-3">
            Matches <code className="font-mono">RateLimitPolicy</code> parameters in the Java backend.
          </p>

          <form onSubmit={(e) => e.preventDefault()} className="space-y-3">
            <div>
              <label className="block text-xs font-medium text-[#64748B] mb-1">Client ID</label>
              <input
                type="text"
                value={clientId}
                onChange={(e) => setClientId(e.target.value)}
                placeholder="e.g. client-analytics"
                className="w-full h-9 px-3 text-sm bg-white border border-[#E2E8F0] rounded-md focus:outline-none focus:border-[#3B82F6]"
              />
            </div>

            <div>
              <label className="block text-xs font-medium text-[#64748B] mb-1">Algorithm</label>
              <select
                value={algorithm}
                onChange={(e) => setAlgorithm(e.target.value as AlgorithmType)}
                className="w-full h-9 px-2.5 text-sm bg-white border border-[#E2E8F0] rounded-md focus:outline-none focus:border-[#3B82F6]"
              >
                <option value="TOKEN_BUCKET">Token Bucket</option>
                <option value="SLIDING_WINDOW">Sliding Window</option>
              </select>
            </div>

            {algorithm === 'TOKEN_BUCKET' ? (
              <>
                <div>
                  <label className="block text-xs font-medium text-[#64748B] mb-1">Bucket Capacity</label>
                  <input
                    type="number"
                    min={1}
                    value={capacity}
                    onChange={(e) => setCapacity(e.target.value)}
                    className="w-full h-9 px-3 text-sm bg-white border border-[#E2E8F0] rounded-md focus:outline-none focus:border-[#3B82F6]"
                  />
                </div>
                <div className="grid grid-cols-3 gap-2">
                  <div>
                    <label className="block text-xs font-medium text-[#64748B] mb-1">Refill Tokens</label>
                    <input
                      type="number"
                      min={1}
                      value={refillTokens}
                      onChange={(e) => setRefillTokens(e.target.value)}
                      className="w-full h-9 px-2.5 text-sm bg-white border border-[#E2E8F0] rounded-md focus:outline-none focus:border-[#3B82F6]"
                    />
                  </div>
                  <div>
                    <label className="block text-xs font-medium text-[#64748B] mb-1">Interval</label>
                    <input
                      type="number"
                      min={1}
                      value={refillInterval}
                      onChange={(e) => setRefillInterval(e.target.value)}
                      className="w-full h-9 px-2.5 text-sm bg-white border border-[#E2E8F0] rounded-md focus:outline-none focus:border-[#3B82F6]"
                    />
                  </div>
                  <div>
                    <label className="block text-xs font-medium text-[#64748B] mb-1">Unit</label>
                    <select
                      value={refillUnit}
                      onChange={(e) => setRefillUnit(e.target.value as 'ms' | 's')}
                      className="w-full h-9 px-2 text-sm bg-white border border-[#E2E8F0] rounded-md focus:outline-none focus:border-[#3B82F6]"
                    >
                      <option value="s">sec</option>
                      <option value="ms">ms</option>
                    </select>
                  </div>
                </div>
              </>
            ) : (
              <div className="grid grid-cols-2 gap-2">
                <div>
                  <label className="block text-xs font-medium text-[#64748B] mb-1">Max Requests</label>
                  <input
                    type="number"
                    min={1}
                    value={maxRequests}
                    onChange={(e) => setMaxRequests(e.target.value)}
                    className="w-full h-9 px-3 text-sm bg-white border border-[#E2E8F0] rounded-md focus:outline-none focus:border-[#3B82F6]"
                  />
                </div>
                <div>
                  <label className="block text-xs font-medium text-[#64748B] mb-1">Window (sec)</label>
                  <input
                    type="number"
                    min={1}
                    value={windowSeconds}
                    onChange={(e) => setWindowSeconds(e.target.value)}
                    className="w-full h-9 px-3 text-sm bg-white border border-[#E2E8F0] rounded-md focus:outline-none focus:border-[#3B82F6]"
                  />
                </div>
              </div>
            )}

            <button
              type="submit"
              disabled
              className="w-full h-9 px-3 text-xs font-medium text-[#64748B] bg-slate-100 border border-[#E2E8F0] rounded-md cursor-not-allowed"
              title="Backend POST /api/policies endpoint is not implemented"
            >
              Save Policy (Requires POST /api/policies)
            </button>
          </form>
        </div>

        <div className="lg:col-span-2 bg-white border border-[#E2E8F0] rounded-lg p-4 shadow-xs overflow-hidden">
          <div className="flex items-center justify-between mb-3">
            <div>
              <h2 className="text-sm font-semibold text-[#1E293B]">Observed Active Policies</h2>
              <p className="text-xs text-[#64748B]">Policies returned by live backend gateway evaluations</p>
            </div>
            <span className="text-xs text-[#64748B]">{observedPolicies.length} policies</span>
          </div>

          {observedPolicies.length === 0 ? (
            <div className="py-12 text-center text-xs text-[#64748B] border border-dashed border-[#E2E8F0] rounded-md">
              No policies observed yet. Send a request on the Dashboard or validate an API key to inspect its active backend policy.
            </div>
          ) : (
            <div className="overflow-x-auto">
              <table className="w-full text-left border-collapse">
                <thead>
                  <tr className="border-b border-[#E2E8F0] text-xs font-medium text-[#64748B]">
                    <th className="py-2 pr-3">Client ID</th>
                    <th className="py-2 pr-3">Algorithm</th>
                    <th className="py-2 pr-3">Configured Limit</th>
                    <th className="py-2 pr-3">Last Remaining</th>
                    <th className="py-2 text-right">Last Seen</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-[#E2E8F0] text-xs">
                  {observedPolicies.map((pol) => (
                    <tr key={pol.clientId} className="hover:bg-slate-50">
                      <td className="py-2.5 pr-3 font-medium text-[#1E293B]">{pol.clientId}</td>
                      <td className="py-2.5 pr-3">
                        <StatusBadge variant="info">{pol.algorithm}</StatusBadge>
                      </td>
                      <td className="py-2.5 pr-3 text-[#1E293B]">{pol.limit}</td>
                      <td className="py-2.5 pr-3 text-[#64748B]">{pol.lastRemaining ?? '—'}</td>
                      <td className="py-2.5 text-right text-[#64748B] whitespace-nowrap">
                        {new Date(pol.lastSeenAt).toLocaleTimeString()}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </div>
      </div>
    </div>
  )
}
