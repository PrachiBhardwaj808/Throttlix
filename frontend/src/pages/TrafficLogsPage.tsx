import React, { useCallback, useEffect, useRef, useState } from 'react'
import { RefreshIcon } from '../components/ui/Icons'
import { StatusBadge, httpStatusVariant } from '../components/ui/StatusBadge'
import { fetchLogs } from '../services/api'
import type { RequestLogRecord } from '../types/throttlix'

const PAGE_SIZE = 10
const POLL_INTERVAL_MS = 3000

export const TrafficLogsPage: React.FC = () => {
  const [logs, setLogs] = useState<RequestLogRecord[]>([])
  const [totalCount, setTotalCount] = useState(0)
  const [search, setSearch] = useState('')
  const [statusFilter, setStatusFilter] = useState<'ALL' | '200' | '429' | 'AUTH' | 'OTHER'>('ALL')
  const [endpointFilter, setEndpointFilter] = useState<string>('ALL')
  const [algorithmFilter, setAlgorithmFilter] = useState<string>('ALL')
  const [page, setPage] = useState(1)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)
  const pollingInFlightRef = useRef(false)

  const loadLogs = useCallback(
    async (silent = false) => {
      if (silent && pollingInFlightRef.current) {
        return
      }
      pollingInFlightRef.current = true
      if (!silent) {
        setLoading(true)
      }
      try {
        const res = await fetchLogs({
          search: search.trim() || undefined,
          status: statusFilter,
          endpoint: endpointFilter,
          algorithm: algorithmFilter,
          page,
          pageSize: PAGE_SIZE,
        })
        setLogs(res.logs)
        setTotalCount(res.totalCount)
        setError(null)
      } catch (err) {
        setError(err instanceof Error ? err.message : 'Failed to load persisted request logs')
      } finally {
        pollingInFlightRef.current = false
        if (!silent) {
          setLoading(false)
        }
      }
    },
    [search, statusFilter, endpointFilter, algorithmFilter, page]
  )

  useEffect(() => {
    void loadLogs(false)
    const timer = window.setInterval(() => {
      void loadLogs(true)
    }, POLL_INTERVAL_MS)
    return () => window.clearInterval(timer)
  }, [loadLogs])

  const totalPages = Math.max(1, Math.ceil(totalCount / PAGE_SIZE))

  return (
    <div className="space-y-5">
      {error && (
        <div className="bg-rose-50 border border-rose-200 rounded-lg p-3 flex items-center justify-between gap-3 text-xs text-rose-700">
          <span>{error}</span>
          <button
            type="button"
            onClick={() => void loadLogs(false)}
            className="px-2.5 py-1 bg-white border border-rose-200 rounded font-medium hover:bg-rose-100"
          >
            Retry
          </button>
        </div>
      )}

      <div className="bg-white border border-[#E2E8F0] rounded-lg p-4 shadow-xs">
        <div className="flex flex-col md:flex-row md:items-center justify-between gap-3 mb-4">
          <div className="flex flex-wrap items-center gap-2 flex-1">
            <input
              type="text"
              value={search}
              onChange={(e) => {
                setSearch(e.target.value)
                setPage(1)
              }}
              placeholder="Search client, key name, endpoint, algorithm, request ID..."
              className="h-9 px-3 text-sm bg-white border border-[#E2E8F0] rounded-md w-full sm:w-72 focus:outline-none focus:border-[#3B82F6]"
            />

            <select
              value={statusFilter}
              onChange={(e) => {
                setStatusFilter(e.target.value as typeof statusFilter)
                setPage(1)
              }}
              className="h-9 px-2.5 text-sm bg-white border border-[#E2E8F0] rounded-md focus:outline-none focus:border-[#3B82F6]"
            >
              <option value="ALL">All Statuses</option>
              <option value="200">200 Allowed</option>
              <option value="429">429 Rejected</option>
              <option value="AUTH">401 / 403 Auth</option>
              <option value="OTHER">Other / Error</option>
            </select>

            <select
              value={endpointFilter}
              onChange={(e) => {
                setEndpointFilter(e.target.value)
                setPage(1)
              }}
              className="h-9 px-2.5 text-sm bg-white border border-[#E2E8F0] rounded-md focus:outline-none focus:border-[#3B82F6]"
            >
              <option value="ALL">All Endpoints</option>
              <option value="/api/limit">/api/limit</option>
              <option value="/api/products">/api/products</option>
              <option value="/api/users">/api/users</option>
            </select>

            <select
              value={algorithmFilter}
              onChange={(e) => {
                setAlgorithmFilter(e.target.value)
                setPage(1)
              }}
              className="h-9 px-2.5 text-sm bg-white border border-[#E2E8F0] rounded-md focus:outline-none focus:border-[#3B82F6]"
            >
              <option value="ALL">All Algorithms</option>
              <option value="TOKEN_BUCKET">Token Bucket</option>
              <option value="SLIDING_WINDOW">Sliding Window</option>
              <option value="NONE">Unauthenticated / None</option>
            </select>
          </div>

          <div className="flex items-center gap-2.5 shrink-0">
            <span className="text-[11px] text-[#64748B]">Polling every 3s</span>
            <button
              type="button"
              onClick={() => void loadLogs(false)}
              disabled={loading}
              className="inline-flex items-center gap-1.5 h-9 px-3 text-xs font-medium text-[#64748B] bg-white border border-[#E2E8F0] rounded-md hover:bg-slate-50"
            >
              <RefreshIcon className={`w-3.5 h-3.5 ${loading ? 'animate-spin' : ''}`} />
              Refresh
            </button>
          </div>
        </div>

        {loading && logs.length === 0 ? (
          <div className="py-12 text-center text-xs text-[#64748B]">Loading persisted request logs from MySQL...</div>
        ) : logs.length === 0 ? (
          <div className="py-12 text-center text-xs text-[#64748B] border border-dashed border-[#E2E8F0] rounded-md">
            No persisted logs found matching the current filters.
          </div>
        ) : (
          <>
            <div className="overflow-x-auto">
              <table className="w-full text-left border-collapse">
                <thead>
                  <tr className="border-b border-[#E2E8F0] text-xs font-medium text-[#64748B]">
                    <th className="py-2 pr-3">Timestamp</th>
                    <th className="py-2 pr-3">Request ID</th>
                    <th className="py-2 pr-3">Method</th>
                    <th className="py-2 pr-3">Endpoint</th>
                    <th className="py-2 pr-3">Client / Key</th>
                    <th className="py-2 pr-3">Algorithm</th>
                    <th className="py-2 pr-3">Status</th>
                    <th className="py-2 pr-3">Decision</th>
                    <th className="py-2 text-right">Latency</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-[#E2E8F0] text-xs">
                  {logs.map((log) => (
                    <tr key={log.logId} className="hover:bg-slate-50">
                      <td className="py-2.5 pr-3 text-[#64748B] whitespace-nowrap">
                        {new Date(log.requestedAt).toLocaleString()}
                      </td>
                      <td className="py-2.5 pr-3 font-mono text-[#64748B]">{log.requestId || `#${log.logId}`}</td>
                      <td className="py-2.5 pr-3 font-mono text-[#1E293B]">{log.httpMethod}</td>
                      <td className="py-2.5 pr-3 font-mono text-[#1E293B]">{log.endpoint}</td>
                      <td className="py-2.5 pr-3 text-[#1E293B]">
                        {log.clientName || 'unauthenticated'}
                        {log.apiKeyName ? <span className="text-[#64748B]"> ({log.apiKeyName})</span> : null}
                      </td>
                      <td className="py-2.5 pr-3 text-[#64748B]">{log.algorithm || '—'}</td>
                      <td className="py-2.5 pr-3">
                        <StatusBadge variant={httpStatusVariant(log.statusCode)}>{log.statusCode}</StatusBadge>
                      </td>
                      <td className="py-2.5 pr-3">
                        <StatusBadge variant={log.allowed ? 'success' : 'warning'}>
                          {log.allowed ? 'ALLOWED' : 'REJECTED'}
                        </StatusBadge>
                      </td>
                      <td className="py-2.5 text-right text-[#64748B] whitespace-nowrap">{log.latencyMs} ms</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>

            <div className="flex items-center justify-between pt-3 mt-3 border-t border-[#E2E8F0] text-xs text-[#64748B]">
              <span>
                Showing {(page - 1) * PAGE_SIZE + 1}–{Math.min(page * PAGE_SIZE, totalCount)} of {totalCount}
              </span>
              <div className="flex items-center gap-1.5">
                <button
                  type="button"
                  onClick={() => setPage((p) => Math.max(1, p - 1))}
                  disabled={page <= 1}
                  className="px-2.5 py-1 rounded border border-[#E2E8F0] bg-white hover:bg-slate-50 disabled:opacity-50"
                >
                  Previous
                </button>
                <span className="px-2">
                  Page {page} / {totalPages}
                </span>
                <button
                  type="button"
                  onClick={() => setPage((p) => Math.min(totalPages, p + 1))}
                  disabled={page >= totalPages}
                  className="px-2.5 py-1 rounded border border-[#E2E8F0] bg-white hover:bg-slate-50 disabled:opacity-50"
                >
                  Next
                </button>
              </div>
            </div>
          </>
        )}
      </div>
    </div>
  )
}
