import React, { useMemo } from 'react'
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
import { BackendGapBanner } from '../components/ui/BackendGapBanner'
import { useTelemetry } from '../context/TelemetryContext'

export const AnalyticsPage: React.FC = () => {
  const { trafficLogs } = useTelemetry()

  const timeSeries = useMemo(() => {
    const map = new Map<string, { time: string; total: number; allowed: number; rejected: number; avgLatency: number; sumLatency: number }>()
    const ordered = [...trafficLogs].reverse()
    for (const log of ordered) {
      const time = new Date(log.timestamp).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit', second: '2-digit' })
      const entry = map.get(time) || { time, total: 0, allowed: 0, rejected: 0, avgLatency: 0, sumLatency: 0 }
      entry.total += 1
      if (log.statusCode === 200) entry.allowed += 1
      if (log.statusCode === 429) entry.rejected += 1
      entry.sumLatency += log.latencyMs
      entry.avgLatency = Math.round(entry.sumLatency / entry.total)
      map.set(time, entry)
    }
    return Array.from(map.values()).slice(-25)
  }, [trafficLogs])

  const clientUsage = useMemo(() => {
    const map = new Map<string, { client: string; allowed: number; rejected: number; total: number }>()
    for (const log of trafficLogs) {
      const client = log.clientId || 'unauthenticated'
      const entry = map.get(client) || { client, allowed: 0, rejected: 0, total: 0 }
      entry.total += 1
      if (log.statusCode === 200) entry.allowed += 1
      if (log.statusCode === 429) entry.rejected += 1
      map.set(client, entry)
    }
    return Array.from(map.values()).sort((a, b) => b.total - a.total)
  }, [trafficLogs])

  const endpointUsage = useMemo(() => {
    const map = new Map<string, { endpoint: string; requests: number; rejected: number }>()
    for (const log of trafficLogs) {
      const entry = map.get(log.endpoint) || { endpoint: log.endpoint, requests: 0, rejected: 0 }
      entry.requests += 1
      if (log.statusCode === 429) entry.rejected += 1
      map.set(log.endpoint, entry)
    }
    return Array.from(map.values()).sort((a, b) => b.requests - a.requests)
  }, [trafficLogs])

  return (
    <div className="space-y-5">
      <BackendGapBanner
        title="Session-Derived Analytics (Persisted /api/analytics Not Implemented)"
        missingEndpoints={['GET /api/analytics']}
        details="The backend does not currently expose an aggregated /api/analytics endpoint. Charts below compute real metrics from live gateway responses captured during your session."
      />

      {trafficLogs.length === 0 ? (
        <div className="bg-white border border-[#E2E8F0] rounded-lg p-12 text-center text-sm text-[#64748B]">
          No analytics data yet. Send requests from the Dashboard or Traffic Logs page to populate live charts.
        </div>
      ) : (
        <div className="grid grid-cols-1 lg:grid-cols-2 gap-4">
          <div className="bg-white border border-[#E2E8F0] rounded-lg p-4 shadow-xs">
            <h3 className="text-sm font-semibold text-[#1E293B]">Request Volume Over Time</h3>
            <p className="text-xs text-[#64748B] mb-3">Total gateway requests per interval</p>
            <div className="h-60">
              <ResponsiveContainer width="100%" height="100%">
                <AreaChart data={timeSeries}>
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
                <BarChart data={timeSeries}>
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
            <p className="text-xs text-[#64748B] mb-3">Allowed vs throttled calls per authenticated client</p>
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
                <BarChart data={endpointUsage} layout="vertical">
                  <CartesianGrid strokeDasharray="3 3" stroke="#E2E8F0" />
                  <XAxis type="number" allowDecimals={false} tick={{ fontSize: 11, fill: '#64748B' }} />
                  <YAxis type="category" dataKey="endpoint" width={100} tick={{ fontSize: 11, fill: '#64748B' }} />
                  <Tooltip />
                  <Bar dataKey="requests" name="Total Requests" fill="#3B82F6" radius={[0, 3, 3, 0]} />
                </BarChart>
              </ResponsiveContainer>
            </div>
          </div>

          <div className="lg:col-span-2 bg-white border border-[#E2E8F0] rounded-lg p-4 shadow-xs">
            <h3 className="text-sm font-semibold text-[#1E293B]">Response Latency Trends</h3>
            <p className="text-xs text-[#64748B] mb-3">Average gateway round-trip latency (ms)</p>
            <div className="h-56">
              <ResponsiveContainer width="100%" height="100%">
                <LineChart data={timeSeries}>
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
