import React from 'react'
import {
  Area,
  AreaChart,
  Bar,
  BarChart,
  CartesianGrid,
  Line,
  LineChart,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts'
import { RefreshIcon } from '../components/ui/Icons'
import { useTelemetry } from '../context/TelemetryContext'

export const AnalyticsPage: React.FC = () => {
  const { analytics, dashboardLoading, dashboardError, refreshDashboard } = useTelemetry()

  const volumeOverTime = analytics?.volumeOverTime ?? []
  const clientUsage = analytics?.clientUsage ?? []
  const topEndpoints = analytics?.topEndpoints ?? []
  const algorithmStats = analytics?.algorithmStats ?? []

  return (
    <div className="space-y-5">
      {dashboardError && (
        <div className="bg-rose-50 border border-rose-200 rounded-lg p-3 flex items-center justify-between gap-3 text-xs text-rose-700">
          <span>{dashboardError}</span>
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
          Aggregated directly from persisted MySQL <code className="font-mono">request_logs</code> · Polling every 3s
        </p>
        <button
          type="button"
          onClick={() => void refreshDashboard()}
          disabled={dashboardLoading}
          className="inline-flex items-center gap-1.5 px-2.5 py-1 text-xs font-medium text-[#64748B] bg-white border border-[#E2E8F0] rounded-md hover:bg-slate-50 self-start sm:self-auto"
        >
          <RefreshIcon className={`w-3.5 h-3.5 ${dashboardLoading ? 'animate-spin' : ''}`} />
          Refresh
        </button>
      </div>

      {!analytics || analytics.totalRequests === 0 ? (
        <div className="bg-white border border-[#E2E8F0] rounded-lg p-12 text-center text-sm text-[#64748B]">
          {dashboardLoading
            ? 'Loading database analytics...'
            : 'No persisted request logs yet. Send external API requests from PowerShell, Terminal, or Postman to view analytics.'}
        </div>
      ) : (
        <div className="grid grid-cols-1 lg:grid-cols-2 gap-4">
          <div className="bg-white border border-[#E2E8F0] rounded-lg p-4 shadow-xs">
            <h3 className="text-sm font-semibold text-[#1E293B]">Request Volume Over Time</h3>
            <p className="text-xs text-[#64748B] mb-3">Total gateway requests per interval</p>
            <div className="h-60">
              <ResponsiveContainer width="100%" height="100%">
                <AreaChart data={volumeOverTime}>
                  <CartesianGrid strokeDasharray="3 3" stroke="#E2E8F0" />
                  <XAxis dataKey="time" tick={{ fontSize: 11, fill: '#64748B' }} />
                  <YAxis allowDecimals={false} tick={{ fontSize: 11, fill: '#64748B' }} />
                  <Tooltip />
                  <Area type="monotone" dataKey="total" name="Requests" stroke="#3B82F6" fill="#EFF6FF" strokeWidth={2} />
                </AreaChart>
              </ResponsiveContainer>
            </div>
          </div>

          <div className="bg-white border border-[#E2E8F0] rounded-lg p-4 shadow-xs">
            <h3 className="text-sm font-semibold text-[#1E293B]">Successful vs Rejected Traffic</h3>
            <p className="text-xs text-[#64748B] mb-3">HTTP 200 Allowed vs HTTP 429 Throttled</p>
            <div className="h-60">
              <ResponsiveContainer width="100%" height="100%">
                <BarChart data={volumeOverTime}>
                  <CartesianGrid strokeDasharray="3 3" stroke="#E2E8F0" />
                  <XAxis dataKey="time" tick={{ fontSize: 11, fill: '#64748B' }} />
                  <YAxis allowDecimals={false} tick={{ fontSize: 11, fill: '#64748B' }} />
                  <Tooltip />
                  <Bar dataKey="allowed" name="Allowed (200)" fill="#3B82F6" radius={[3, 3, 0, 0]} />
                  <Bar dataKey="rejected" name="Rejected (429)" fill="#F59E0B" radius={[3, 3, 0, 0]} />
                </BarChart>
              </ResponsiveContainer>
            </div>
          </div>

          <div className="bg-white border border-[#E2E8F0] rounded-lg p-4 shadow-xs">
            <h3 className="text-sm font-semibold text-[#1E293B]">Client-Wise API Usage</h3>
            <p className="text-xs text-[#64748B] mb-3">Allowed vs throttled calls per client</p>
            <div className="h-60">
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
          </div>

          <div className="bg-white border border-[#E2E8F0] rounded-lg p-4 shadow-xs">
            <h3 className="text-sm font-semibold text-[#1E293B]">Most Frequently Accessed Endpoints</h3>
            <p className="text-xs text-[#64748B] mb-3">Request distribution across gateway routes</p>
            <div className="h-60">
              <ResponsiveContainer width="100%" height="100%">
                <BarChart data={topEndpoints} layout="vertical">
                  <CartesianGrid strokeDasharray="3 3" stroke="#E2E8F0" />
                  <XAxis type="number" allowDecimals={false} tick={{ fontSize: 11, fill: '#64748B' }} />
                  <YAxis type="category" dataKey="endpoint" width={100} tick={{ fontSize: 11, fill: '#64748B' }} />
                  <Tooltip />
                  <Bar dataKey="total" name="Total Requests" fill="#3B82F6" radius={[0, 3, 3, 0]} />
                </BarChart>
              </ResponsiveContainer>
            </div>
          </div>

          <div className="bg-white border border-[#E2E8F0] rounded-lg p-4 shadow-xs">
            <h3 className="text-sm font-semibold text-[#1E293B]">Algorithm-Wise Breakdown</h3>
            <p className="text-xs text-[#64748B] mb-3">Traffic evaluated per algorithm</p>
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
          </div>

          <div className="bg-white border border-[#E2E8F0] rounded-lg p-4 shadow-xs">
            <h3 className="text-sm font-semibold text-[#1E293B]">Response Latency Trends</h3>
            <p className="text-xs text-[#64748B] mb-3">Average gateway round-trip latency (ms)</p>
            <div className="h-56">
              <ResponsiveContainer width="100%" height="100%">
                <LineChart data={volumeOverTime}>
                  <CartesianGrid strokeDasharray="3 3" stroke="#E2E8F0" />
                  <XAxis dataKey="time" tick={{ fontSize: 11, fill: '#64748B' }} />
                  <YAxis tick={{ fontSize: 11, fill: '#64748B' }} unit=" ms" />
                  <Tooltip />
                  <Line type="monotone" dataKey="avgLatency" name="Avg Latency (ms)" stroke="#3B82F6" strokeWidth={2} dot={{ r: 3 }} />
                </LineChart>
              </ResponsiveContainer>
            </div>
          </div>
        </div>
      )}
    </div>
  )
}
