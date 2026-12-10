import React, { useMemo, useState } from 'react'
import { GatewayRequestRunner } from '../components/GatewayRequestRunner'
import { BackendGapBanner } from '../components/ui/BackendGapBanner'
import { ConfirmModal } from '../components/ui/ConfirmModal'
import { StatusBadge, httpStatusVariant } from '../components/ui/StatusBadge'
import { useTelemetry } from '../context/TelemetryContext'

const PAGE_SIZE = 10

export const TrafficLogsPage: React.FC = () => {
  const { trafficLogs, clearTelemetry } = useTelemetry()
  const [search, setSearch] = useState('')
  const [statusFilter, setStatusFilter] = useState<'ALL' | '200' | '429' | 'AUTH' | 'OTHER'>('ALL')
  const [endpointFilter, setEndpointFilter] = useState<string>('ALL')
  const [page, setPage] = useState(1)
  const [confirmClearOpen, setConfirmClearOpen] = useState(false)

  const filteredLogs = useMemo(() => {
    const q = search.trim().toLowerCase()
    return trafficLogs.filter((log) => {
      if (statusFilter === '200' && log.statusCode !== 200) return false
      if (statusFilter === '429' && log.statusCode !== 429) return false
      if (statusFilter === 'AUTH' && log.statusCode !== 401 && log.statusCode !== 403) return false
      if (statusFilter === 'OTHER' && (log.statusCode === 200 || log.statusCode === 429 || log.statusCode === 401 || log.statusCode === 403)) return false
      if (endpointFilter !== 'ALL' && log.endpoint !== endpointFilter) return false

      if (q) {
        const hay = `${log.clientId || ''} ${log.maskedKey} ${log.endpoint} ${log.message} ${log.algorithm || ''}`.toLowerCase()
        if (!hay.includes(q)) return false
      }
      return true
    })
  }, [trafficLogs, search, statusFilter, endpointFilter])

  const totalPages = Math.max(1, Math.ceil(filteredLogs.length / PAGE_SIZE))
  const currentPage = Math.min(page, totalPages)
  const pagedLogs = filteredLogs.slice((currentPage - 1) * PAGE_SIZE, currentPage * PAGE_SIZE)

  return (
    <div className="space-y-5">
      <BackendGapBanner
        title="Live Session Telemetry (Persisted Backend Log Endpoint Not Implemented)"
        missingEndpoints={['GET /api/logs']}
        details="The backend does not yet expose a persisted /api/logs endpoint or request_logs table. All rows below are real HTTP responses received directly from the backend gateway during this session."
      />

      <GatewayRequestRunner />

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
              placeholder="Search client, masked key, endpoint, message..."
              className="h-9 px-3 text-sm bg-white border border-[#E2E8F0] rounded-md w-full sm:w-64 focus:outline-none focus:border-[#3B82F6]"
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
          </div>

          <button
            type="button"
            onClick={() => setConfirmClearOpen(true)}
            disabled={trafficLogs.length === 0}
            className="h-9 px-3 text-xs font-medium text-[#64748B] bg-white border border-[#E2E8F0] rounded-md hover:bg-slate-50 disabled:opacity-50"
          >
            Clear Session Logs
          </button>
        </div>

        {pagedLogs.length === 0 ? (
          <div className="py-12 text-center text-xs text-[#64748B] border border-dashed border-[#E2E8F0] rounded-md">
            {trafficLogs.length === 0
              ? 'No traffic logs recorded yet. Send a request using the runner above.'
              : 'No logs match the current search or filter criteria.'}
          </div>
        ) : (
          <>
            <div className="overflow-x-auto">
              <table className="w-full text-left border-collapse">
                <thead>
                  <tr className="border-b border-[#E2E8F0] text-xs font-medium text-[#64748B]">
                    <th className="py-2 pr-3">Timestamp</th>
                    <th className="py-2 pr-3">Method</th>
                    <th className="py-2 pr-3">Endpoint</th>
                    <th className="py-2 pr-3">Client / Key</th>
                    <th className="py-2 pr-3">Algorithm</th>
                    <th className="py-2 pr-3">HTTP Status</th>
                    <th className="py-2 pr-3">Remaining</th>
                    <th className="py-2 pr-3">Latency</th>
                    <th className="py-2">Message</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-[#E2E8F0] text-xs">
                  {pagedLogs.map((log) => (
                    <tr key={log.id} className="hover:bg-slate-50">
                      <td className="py-2.5 pr-3 text-[#64748B] whitespace-nowrap">
                        {new Date(log.timestamp).toLocaleTimeString()}
                      </td>
                      <td className="py-2.5 pr-3 font-mono text-[#1E293B]">{log.method}</td>
                      <td className="py-2.5 pr-3 font-mono text-[#1E293B]">{log.endpoint}</td>
                      <td className="py-2.5 pr-3 text-[#1E293B]">
                        {log.clientId ? (
                          <span>
                            {log.clientId}{' '}
                            <span className="text-[#64748B] font-mono">({log.maskedKey})</span>
                          </span>
                        ) : (
                          <span className="font-mono text-[#64748B]">{log.maskedKey}</span>
                        )}
                      </td>
                      <td className="py-2.5 pr-3 text-[#64748B]">{log.algorithm || '—'}</td>
                      <td className="py-2.5 pr-3">
                        <StatusBadge variant={httpStatusVariant(log.statusCode)}>
                          {log.statusCode === 0 ? 'ERR' : log.statusCode}
                        </StatusBadge>
                      </td>
                      <td className="py-2.5 pr-3 text-[#1E293B]">
                        {log.remainingCapacity !== null ? log.remainingCapacity : '—'}
                      </td>
                      <td className="py-2.5 pr-3 text-[#64748B] whitespace-nowrap">{log.latencyMs} ms</td>
                      <td className="py-2.5 text-[#64748B] max-w-xs truncate" title={log.message}>
                        {log.message}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>

            <div className="flex items-center justify-between pt-3 mt-3 border-t border-[#E2E8F0] text-xs text-[#64748B]">
              <span>
                Showing {(currentPage - 1) * PAGE_SIZE + 1}–{Math.min(currentPage * PAGE_SIZE, filteredLogs.length)} of{' '}
                {filteredLogs.length}
              </span>
              <div className="flex items-center gap-1.5">
                <button
                  type="button"
                  onClick={() => setPage((p) => Math.max(1, p - 1))}
                  disabled={currentPage <= 1}
                  className="px-2.5 py-1 rounded border border-[#E2E8F0] bg-white hover:bg-slate-50 disabled:opacity-50"
                >
                  Previous
                </button>
                <span className="px-2">
                  Page {currentPage} / {totalPages}
                </span>
                <button
                  type="button"
                  onClick={() => setPage((p) => Math.min(totalPages, p + 1))}
                  disabled={currentPage >= totalPages}
                  className="px-2.5 py-1 rounded border border-[#E2E8F0] bg-white hover:bg-slate-50 disabled:opacity-50"
                >
                  Next
                </button>
              </div>
            </div>
          </>
        )}
      </div>

      <ConfirmModal
        open={confirmClearOpen}
        title="Clear Session Traffic Logs"
        message="This clears all locally recorded gateway responses from this browser session."
        confirmLabel="Clear Logs"
        onCancel={() => setConfirmClearOpen(false)}
        onConfirm={() => {
          clearTelemetry()
          setConfirmClearOpen(false)
        }}
      />
    </div>
  )
}
