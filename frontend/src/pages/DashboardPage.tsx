import React, { useMemo } from 'react'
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
import { GatewayRequestRunner } from '../components/GatewayRequestRunner'
import { StatusBadge, httpStatusVariant } from '../components/ui/StatusBadge'
import { useTelemetry } from '../context/TelemetryContext'

export const DashboardPage: React.FC = () => {
  const { trafficLogs, observedKeys } = useTelemetry()

  const stats = useMemo(() => {
    const total = trafficLogs.length
    const allowed = trafficLogs.filter((l) => l.statusCode === 200).length
    const blocked = trafficLogs.filter((l) => l.statusCode === 429).length
    const activeKeys = observedKeys.filter((k) => k.status === 'ACTIVE').length
    return { total, allowed, blocked, activeKeys }
  }, [trafficLogs, observedKeys])

  const timeSeries = useMemo(() => {
    const buckets = new Map<string, { time: string; allowed: number; rejected: number; total: number }>()
    const chronological = [...trafficLogs].reverse()
    for (const log of chronological) {
      const date = new Date(log.timestamp)
      const label = date.toLocaleTimeString([], { hour: '2-digit', minute: '2-digit', second: '2-digit' })
      const current = buckets.get(label) || { time: label, allowed: 0, rejected: 0, total: 0 }
      current.total += 1
      if (log.statusCode === 200) current.allowed += 1
      if (log.statusCode === 429) current.rejected += 1
      buckets.set(label, current)
    }
    return Array.from(buckets.values()).slice(-20)
  }, [trafficLogs])

  const topEndpoints = useMemo(() => {
    const map = new Map<string, { endpoint: string; count: number; allowed: number; blocked: number }>()
    for (const log of trafficLogs) {
      const entry = map.get(log.endpoint) || { endpoint: log.endpoint, count: 0, allowed: 0, blocked: 0 }
      entry.count += 1
      if (log.statusCode === 200) entry.allowed += 1
      if (log.statusCode === 429) entry.blocked += 1
      map.set(log.endpoint, entry)
    }
    return Array.from(map.values()).sort((a, b) => b.count - a.count)
  }, [trafficLogs])

  const recentLogs = trafficLogs.slice(0, 8)

  return (
    <div className="space-y-5">
      <div className="grid grid-cols-1 sm:grid-cols-2 xl:grid-cols-4 gap-4">
        <div className="bg-white border border-[#E2E8F0] rounded-lg p-4 shadow-xs">
          <p className="text-xs font-medium text-[#64748B]">Total API Requests</p>
          <p className="text-2xl font-semibold text-[#1E293B] mt-1">{stats.total}</p>
          <p className="text-xs text-[#64748B] mt-1">Observed in current session</p>
        </div>

        <div className="bg-white border border-[#E2E8F0] rounded-lg p-4 shadow-xs">
          <p className="text-xs font-medium text-[#64748B]">Successful Requests</p>
          <p className="text-2xl font-semibold text-emerald-600 mt-1">{stats.allowed}</p>
          <p className="text-xs text-[#64748B] mt-1">HTTP 200 OK responses</p>
        </div>

        <div className="bg-white border border-[#E2E8F0] rounded-lg p-4 shadow-xs">
          <p className="text-xs font-medium text-[#64748B]">Blocked Requests (HTTP 429)</p>
          <p className="text-2xl font-semibold text-amber-600 mt-1">{stats.blocked}</p>
          <p className="text-xs text-[#64748B] mt-1">Rate limit enforced</p>
        </div>

        <div className="bg-white border border-[#E2E8F0] rounded-lg p-4 shadow-xs">
          <p className="text-xs font-medium text-[#64748B]">Active API Keys</p>
          <p className="text-2xl font-semibold text-[#3B82F6] mt-1">{stats.activeKeys}</p>
          <p className="text-xs text-[#64748B] mt-1">Verified via gateway</p>
        </div>
      </div>

      <GatewayRequestRunner />

      <div className="grid grid-cols-1 lg:grid-cols-2 gap-4">
        <div className="bg-white border border-[#E2E8F0] rounded-lg p-4 shadow-xs">
          <h3 className="text-sm font-semibold text-[#1E293B]">Request Traffic Over Time</h3>
          <p className="text-xs text-[#64748B] mb-3">Live request volume by timestamp</p>
          {timeSeries.length === 0 ? (
            <div className="h-56 flex items-center justify-center text-xs text-[#64748B] border border-dashed border-[#E2E8F0] rounded-md">
              Send a request above to view real traffic volume over time.
            </div>
          ) : (
            <div className="h-56">
              <ResponsiveContainer width="100%" height="100%">
                <AreaChart data={timeSeries}>
                  <CartesianGrid strokeDasharray="3 3" stroke="#E2E8F0" />
                  <XAxis dataKey="time" tick={{ fontSize: 11, fill: '#64748B' }} />
                  <YAxis allowDecimals={false} tick={{ fontSize: 11, fill: '#64748B' }} />
                  <Tooltip />
                  <Area
                    type="monotone"
                    dataKey="total"
                    name="Total Requests"
                    stroke="#3B82F6"
                    fill="#EFF6FF"
                    strokeWidth={2}
                  />
                </AreaChart>
              </ResponsiveContainer>
            </div>
          )}
        </div>

        <div className="bg-white border border-[#E2E8F0] rounded-lg p-4 shadow-xs">
          <h3 className="text-sm font-semibold text-[#1E293B]">Allowed vs Rejected Requests</h3>
          <p className="text-xs text-[#64748B] mb-3">HTTP 200 vs HTTP 429 distribution</p>
          {timeSeries.length === 0 ? (
            <div className="h-56 flex items-center justify-center text-xs text-[#64748B] border border-dashed border-[#E2E8F0] rounded-md">
              No gateway responses recorded yet.
            </div>
          ) : (
            <div className="h-56">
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
          )}
        </div>
      </div>

      <div className="grid grid-cols-1 lg:grid-cols-3 gap-4">
        <div className="bg-white border border-[#E2E8F0] rounded-lg p-4 shadow-xs">
          <h3 className="text-sm font-semibold text-[#1E293B] mb-3">Most Frequently Accessed Endpoints</h3>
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
                      {ep.allowed} allowed · {ep.blocked} blocked
                    </p>
                  </div>
                  <span className="text-sm font-semibold text-[#3B82F6]">{ep.count}</span>
                </div>
              ))}
            </div>
          )}
        </div>

        <div className="lg:col-span-2 bg-white border border-[#E2E8F0] rounded-lg p-4 shadow-xs overflow-hidden">
          <h3 className="text-sm font-semibold text-[#1E293B] mb-3">Recent API Activity</h3>
          {recentLogs.length === 0 ? (
            <p className="text-xs text-[#64748B] py-8 text-center border border-dashed border-[#E2E8F0] rounded-md">
              No recent activity. Use the Live Gateway Request Runner above to send requests.
            </p>
          ) : (
            <div className="overflow-x-auto">
              <table className="w-full text-left border-collapse">
                <thead>
                  <tr className="border-b border-[#E2E8F0] text-xs font-medium text-[#64748B]">
                    <th className="py-2 pr-3">Time</th>
                    <th className="py-2 pr-3">Endpoint</th>
                    <th className="py-2 pr-3">Client</th>
                    <th className="py-2 pr-3">Status</th>
                    <th className="py-2 text-right">Latency</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-[#E2E8F0] text-xs">
                  {recentLogs.map((log) => (
                    <tr key={log.id} className="hover:bg-slate-50">
                      <td className="py-2 pr-3 text-[#64748B] whitespace-nowrap">
                        {new Date(log.timestamp).toLocaleTimeString()}
                      </td>
                      <td className="py-2 pr-3 font-mono text-[#1E293B]">
                        {log.method} {log.endpoint}
                      </td>
                      <td className="py-2 pr-3 text-[#1E293B]">{log.clientId || log.maskedKey}</td>
                      <td className="py-2 pr-3">
                        <StatusBadge variant={httpStatusVariant(log.statusCode)}>
                          {log.statusCode === 0 ? 'ERR' : log.statusCode}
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
    </div>
  )
}
