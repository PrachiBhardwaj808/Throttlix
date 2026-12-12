import React from 'react'
import { useTelemetry } from '../../context/TelemetryContext'
import type { NavPage } from '../../types/throttlix'
import { MenuIcon, RefreshIcon } from '../ui/Icons'

const PAGE_TITLES: Record<NavPage, { title: string; subtitle: string }> = {
  dashboard: {
    title: 'Dashboard',
    subtitle: 'Live gateway health, external request telemetry, and rate-limit analytics',
  },
  'api-keys': {
    title: 'API Key Management',
    subtitle: 'Manage registered clients, issue SHA-256 hashed API keys, and revoke credentials',
  },
  policies: {
    title: 'Rate Limit Policies',
    subtitle: 'Configure Token Bucket & Sliding Window policies and client assignments',
  },
  'traffic-logs': {
    title: 'API Traffic Monitoring',
    subtitle: 'Inspect persisted external HTTP requests, status codes, algorithms, and latency',
  },
  analytics: {
    title: 'Analytics',
    subtitle: 'Traffic volume, allowed vs HTTP 429 rejections, client usage, and latency trends',
  },
}

interface HeaderProps {
  activePage: NavPage
  onOpenMobileMenu: () => void
}

export const Header: React.FC<HeaderProps> = ({ activePage, onOpenMobileMenu }) => {
  const { health, healthLoading, refreshHealth } = useTelemetry()
  const meta = PAGE_TITLES[activePage]

  return (
    <header className="h-14 bg-white border-b border-[#E2E8F0] px-4 lg:px-6 flex items-center justify-between gap-4 shrink-0">
      <div className="flex items-center gap-3 min-w-0">
        <button
          type="button"
          onClick={onOpenMobileMenu}
          className="lg:hidden p-1.5 rounded-md text-[#64748B] hover:bg-slate-100"
          aria-label="Open navigation"
        >
          <MenuIcon />
        </button>
        <div className="min-w-0">
          <h1 className="text-base font-semibold text-[#1E293B] truncate">{meta.title}</h1>
          <p className="text-xs text-[#64748B] truncate hidden sm:block">{meta.subtitle}</p>
        </div>
      </div>

      <div className="flex items-center gap-2.5 shrink-0">
        <div
          className={`inline-flex items-center gap-2 px-2.5 py-1 rounded-md border text-xs font-medium ${
            healthLoading
              ? 'bg-slate-50 border-[#E2E8F0] text-[#64748B]'
              : health.ok
                ? 'bg-emerald-50 border-emerald-200 text-emerald-700'
                : 'bg-rose-50 border-rose-200 text-rose-700'
          }`}
          title={health.error || `Checked /api/health (${health.latencyMs ?? 0} ms)`}
        >
          <span
            className={`w-2 h-2 rounded-full ${
              healthLoading ? 'bg-slate-400' : health.ok ? 'bg-emerald-500' : 'bg-rose-500'
            }`}
          />
          <span>
            {healthLoading
              ? 'Checking Gateway...'
              : health.ok
                ? `Gateway Online (${health.latencyMs ?? 0} ms)`
                : 'Gateway Offline'}
          </span>
        </div>

        <button
          type="button"
          onClick={() => void refreshHealth()}
          disabled={healthLoading}
          className="p-1.5 rounded-md border border-[#E2E8F0] bg-white text-[#64748B] hover:text-[#1E293B] hover:bg-slate-50 disabled:opacity-50"
          title="Refresh /api/health"
          aria-label="Refresh backend health"
        >
          <RefreshIcon className={`w-4 h-4 ${healthLoading ? 'animate-spin' : ''}`} />
        </button>
      </div>
    </header>
  )
}
