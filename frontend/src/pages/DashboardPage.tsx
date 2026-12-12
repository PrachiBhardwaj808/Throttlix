import React from 'react'
import {
  Area,
  AreaChart,
  Bar,
  BarChart,
  CartesianGrid,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts'
import { RefreshIcon } from '../components/ui/Icons'
import { StatusBadge, httpStatusVariant } from '../components/ui/StatusBadge'
import { useTelemetry } from '../context/TelemetryContext'

export const DashboardPage: React.FC = () => {
  const { analytics, recentLogs, dashboardLoading, dashboardError, lastUpdatedAt, refreshDashboard } = useTelemetry()

  const totalRequests = analytics?.totalRequests ?? 0
  const successfulRequests = analytics?.successfulRequests ?? 0
  const blockedRequests = analytics?.blockedRequests ?? 0
  const activeApiKeys = analytics?.activeApiKeys ?? 0
  const volumeOverTime = analytics?.volumeOverTime ?? []
  const topEndpoints = analytics?.topEndpoints ?? []
  const algorithmStats = analytics?.algorithmStats ?? []
  const clientUsage = analytics?.clientUsage ?? []

  return (
    <div className="space-y-5">
      {dashboardError && (
        <div className="bg-rose-50 border border-rose-200 rounded-lg p-3 flex items-center justify-between gap-3 text-xs text-rose-700">
          <span>Database analytics error: {dashboardError}</span>
          <button
            type="button"
            onClick={() => void refreshDashboard()}
            className="px-2.5 py-1 bg-white border border-rose-200 rounded font-medium hover:bg-rose-100"
          >
            Retry
          </button>
        </div>
      )}

      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-2">
        <p className="text-xs text-[#64748B]">
          Live metrics computed from MySQL <code className="font-mono">request_logs</code> and{' '}
          <code className="font-mono">api_keys</code> · Polling every 3s
          {lastUpdatedAt ? ` · Updated ${new Date(lastUpdatedAt).toLocaleTimeString()}` : ''}
        </p>
        <button
          type="button"
          onClick={() => void refreshDashboard()}
          disabled={dashboardLoading}
          className="inline-flex items-center gap-1.5 px-2.5 py-1 text-xs font-medium text-[#64748B] bg-white border border-[#E2E8F0] rounded-md hover:bg-slate-50 disabled:opacity-50 self-start sm:self-auto"
        >
          <RefreshIcon className={`w-3.5 h-3.5 ${dashboardLoading ? 'animate-spin' : ''}`} />
          Refresh
        </button>
      </div>

      <div className="grid grid-cols-1 sm:grid-cols-2 xl:grid-cols-4 gap-4">
        <div className="bg-white border border-[#E2E8F0] rounded-lg p-4 shadow-xs">
          <p className="text-xs font-medium text-[#64748B]">Total API Requests</p>
          <p className="text-2xl font-semibold text-[#1E293B] mt-1">{dashboardLoading && !analytics ? '—' : totalRequests}</p>
          <p className="text-xs text-[#64748B] mt-1">Persisted in MySQL</p>
        </div>

        <div className="bg-white border border-[#E2E8F0] rounded-lg p-4 shadow-xs">
          <p className="text-xs font-medium text-[#64748B]">Successful Requests</p>
          <p className="text-2xl font-semibold text-emerald-600 mt-1">{dashboardLoading && !analytics ? '—' : successfulRequests}</p>
          <p className="text-xs text-[#64748B] mt-1">HTTP 200 OK responses</p>
        </div>

        <div className="bg-white border border-[#E2E8F0] rounded-lg p-4 shadow-xs">
          <p className="text-xs font-medium text-[#64748B]">Rejected Requests (HTTP 429)</p>
          <p className="text-2xl font-semibold text-amber-600 mt-1">{dashboardLoading && !analytics ? '—' : blockedRequests}</p>
          <p className="text-xs text-[#64748B] mt-1">Rate limit enforced</p>
        </div>

        <div className="bg-white border border-[#E2E8F0] rounded-lg p-4 shadow-xs">
          <p className="text-xs font-medium text-[#64748B]">Active API Keys</p>
          <p className="text-2xl font-semibold text-[#3B82F6] mt-1">{dashboardLoading && !analytics ? '—' : activeApiKeys}</p>
          <p className="text-xs text-[#64748B] mt-1">Active keys in database</p>
        </div>
      </div>

      <div className="grid grid-cols-1 lg:grid-cols-2 gap-4">
        <div className="bg-white border border-[#E2E8F0] rounded-lg p-4 shadow-xs">
          <h3 className="text-sm font-semibold text-[#1E293B]">Traffic Trends</h3>
          <p className="text-xs text-[#64748B] mb-3">Historical request volume from MySQL</p>
          {volumeOverTime.length === 0 ? (
            <div className="h-56 flex items-center justify-center text-xs text-[#64748B] border border-dashed border-[#E2E8F0] rounded-md text-center px-4">
              No persisted request logs yet. Send external HTTP requests via terminal or Postman to record traffic.
            </div>
          ) : (
            <div className="h-56">
              <ResponsiveContainer width="100%" height="100%">
                <AreaChart data={volumeOverTime}>
                  <CartesianGrid strokeDasharray="3 3" stroke="#E2E8F0" />
                  <XAxis dataKey="time" tick={{ fontSize: 11, fill: '#64748B' }} />
                  <YAxis allowDecimals={false} tick={{ fontSize: 11, fill: '#64748B' }} />
                  <Tooltip />
                  <Area type="monotone" dataKey="total" name="Total Requests" stroke="#3B82F6" fill="#EFF6FF" strokeWidth={2} />
                </AreaChart>
              </ResponsiveContainer>
            </div>
          )}
        </div>

        <div className="bg-white border border-[#E2E8F0] rounded-lg p-4 shadow-xs">
          <h3 className="text-sm font-semibold text-[#1E293B]">Algorithm-Wise Usage</h3>
          <p className="text-xs text-[#64748B] mb-3">Allowed vs Rejected requests by rate-limit algorithm</p>
          {algorithmStats.length === 0 ? (
            <div className="h-56 flex items-center justify-center text-xs text-[#64748B] border border-dashed border-[#E2E8F0] rounded-md">
              No algorithm metrics recorded yet.
            </div>
          ) : (
            <div className="h-56">
              <ResponsiveContainer width="100%" height="100%">
                <BarChart data={algorithmStats}>
                  <CartesianGrid strokeDasharray="3 3" stroke="#E2E8F0" />
                  <XAxis dataKey="algorithm" tick={{ fontSize: 11, fill: '#64748B' }} />
                  <YAxis allowDecimals={false} tick={{ fontSize: 11, fill: '#64748B' }} />
                  <Tooltip />
                  <Bar dataKey="allowed" name="Allowed" fill="#3B82F6" radius={[3, 3, 0, 0]} />
                  <Bar dataKey="rejected" name="Rejected (429)" fill="#F59E0B" radius={[3, 3, 0, 0]} />
                </BarChart>
              </ResponsiveContainer>
            </div>
          )}
        </div>
      </div>

      <div className="grid grid-cols-1 lg:grid-cols-2 gap-4">
        <div className="bg-white border border-[#E2E8F0] rounded-lg p-4 shadow-xs">
          <h3 className="text-sm font-semibold text-[#1E293B]">Client-Wise Traffic</h3>
          <p className="text-xs text-[#64748B] mb-3">Allowed vs HTTP 429 throttled requests per client</p>
          {clientUsage.length === 0 ? (
            <div className="h-52 flex items-center justify-center text-xs text-[#64748B] border border-dashed border-[#E2E8F0] rounded-md">
              No client traffic recorded yet.
            </div>
          ) : (
            <div className="h-52">
              <ResponsiveContainer width="100%" height="100%">
                <BarChart data={clientUsage}>
                  <CartesianGrid strokeDasharray="3 3" stroke="#E2E8F0" />
                  <XAxis dataKey="client" tick={{ fontSize: 11, fill: '#64748B' }} />
                  <YAxis allowDecimals={false} tick={{ fontSize: 11, fill: '#64748B' }} />
                  <Tooltip />
                  <Bar dataKey="allowed" name="Allowed" fill="#3B82F6" radius={[3, 3, 0, 0]} />
                  <Bar dataKey="rejected" name="Rejected (429)" fill="#F59E0B" radius={[3, 3, 0, 0]} />
                </BarChart>
              </ResponsiveContainer>
            </div>
          )}
        </div>

        <div className="bg-white border border-[#E2E8F0] rounded-lg p-4 shadow-xs">
          <h3 className="text-sm font-semibold text-[#1E293B]">Most Frequently Accessed Endpoints</h3>
          <p className="text-xs text-[#64748B] mb-3">Persisted traffic breakdown by gateway route</p>
          {topEndpoints.length === 0 ? (
            <p className="text-xs text-[#64748B] py-8 text-center border border-dashed border-[#E2E8F0] rounded-md">
              No endpoint traffic recorded yet.
            </p>
          ) : (
            <div className="space-y-2.5">
              {topEndpoints.map((ep) => (
                <div key={ep.endpoint} className="flex items-center justify-between p-2.5 rounded-md bg-[#F8FAFC] border border-[#E2E8F0]">
                  <div>
                    <p className="text-xs font-mono font-medium text-[#1E293B]">{ep.endpoint}</p>
                    <p className="text-[11px] text-[#64748B]">
                      {ep.allowed} allowed · {ep.rejected} blocked
                    </p>
                  </div>
                  <span className="text-sm font-semibold text-[#3B82F6]">{ep.total}</span>
                </div>
              ))}
            </div>
          )}
        </div>
      </div>

      <div className="bg-white border border-[#E2E8F0] rounded-lg p-4 shadow-xs overflow-hidden">
        <div className="flex items-center justify-between mb-3">
          <div>
            <h3 className="text-sm font-semibold text-[#1E293B]">Recent Request Logs</h3>
            <p className="text-xs text-[#64748B]">Latest external gateway requests persisted in MySQL</p>
          </div>
        </div>
        {recentLogs.length === 0 ? (
          <p className="text-xs text-[#64748B] py-8 text-center border border-dashed border-[#E2E8F0] rounded-md">
            No persisted requests yet. Send API requests from PowerShell, Windows Terminal, or Postman to observe live logs.
          </p>
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full text-left border-collapse">
              <thead>
                <tr className="border-b border-[#E2E8F0] text-xs font-medium text-[#64748B]">
                  <th className="py-2 pr-3">Time</th>
                  <th className="py-2 pr-3">Endpoint</th>
                  <th className="py-2 pr-3">Client / Key</th>
                  <th className="py-2 pr-3">Algorithm</th>
                  <th className="py-2 pr-3">Status</th>
                  <th className="py-2 pr-3">Decision</th>
                  <th className="py-2 text-right">Latency</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-[#E2E8F0] text-xs">
                {recentLogs.map((log) => (
                  <tr key={log.logId} className="hover:bg-slate-50">
                    <td className="py-2 pr-3 text-[#64748B] whitespace-nowrap">
                      {new Date(log.requestedAt).toLocaleTimeString()}
                    </td>
                    <td className="py-2 pr-3 font-mono text-[#1E293B]">
                      {log.httpMethod} {log.endpoint}
                    </td>
                    <td className="py-2 pr-3 text-[#1E293B]">
                      {log.clientName || 'unauthenticated'}
                      {log.apiKeyName ? <span className="text-[#64748B]"> ({log.apiKeyName})</span> : null}
                    </td>
                    <td className="py-2 pr-3 text-[#64748B]">{log.algorithm || '—'}</td>
                    <td className="py-2 pr-3">
                      <StatusBadge variant={httpStatusVariant(log.statusCode)}>{log.statusCode}</StatusBadge>
                    </td>
                    <td className="py-2 pr-3">
                      <StatusBadge variant={log.allowed ? 'success' : 'warning'}>
                        {log.allowed ? 'ALLOWED' : 'REJECTED'}
                      </StatusBadge>
                    </td>
                    <td className="py-2 text-right text-[#64748B]">{log.latencyMs} ms</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </div>
    </div>
  )
}
