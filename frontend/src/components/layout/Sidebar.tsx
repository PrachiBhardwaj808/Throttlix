import React from 'react'
import { getConfiguredBackendUrl } from '../../services/api'
import type { NavPage } from '../../types/throttlix'
import {
  ActivityIcon,
  ChartIcon,
  DashboardIcon,
  KeyIcon,
  ShieldIcon,
} from '../ui/Icons'

interface SidebarProps {
  activePage: NavPage
  onSelectPage: (page: NavPage) => void
  mobileOpen: boolean
  onCloseMobile: () => void
}

const NAV_ITEMS: { id: NavPage; label: string; icon: React.FC<{ className?: string }> }[] = [
  { id: 'dashboard', label: 'Dashboard', icon: DashboardIcon },
  { id: 'api-keys', label: 'API Keys', icon: KeyIcon },
  { id: 'policies', label: 'Policies', icon: ShieldIcon },
  { id: 'traffic-logs', label: 'Traffic Logs', icon: ActivityIcon },
  { id: 'analytics', label: 'Analytics', icon: ChartIcon },
]

export const Sidebar: React.FC<SidebarProps> = ({
  activePage,
  onSelectPage,
  mobileOpen,
  onCloseMobile,
}) => {
  const handleNav = (page: NavPage) => {
    onSelectPage(page)
    onCloseMobile()
  }

  return (
    <>
      {mobileOpen && (
        <div
          className="fixed inset-0 z-30 bg-slate-900/25 lg:hidden"
          onClick={onCloseMobile}
        />
      )}

      <aside
        className={`fixed inset-y-0 left-0 z-40 w-60 bg-white border-r border-[#E2E8F0] flex flex-col transition-transform duration-150 lg:static lg:translate-x-0 ${
          mobileOpen ? 'translate-x-0' : '-translate-x-full'
        }`}
      >
        <div className="h-14 px-5 flex items-center gap-2.5 border-b border-[#E2E8F0]">
          <div className="w-7 h-7 rounded-md bg-[#3B82F6] flex items-center justify-center text-white font-semibold text-sm">
            T
          </div>
          <div>
            <span className="font-semibold text-[#1E293B] text-base tracking-tight">Throttlix</span>
            <span className="block text-[11px] text-[#64748B] leading-none">API Gateway</span>
          </div>
        </div>

        <nav className="flex-1 p-3 space-y-1">
          {NAV_ITEMS.map((item) => {
            const Icon = item.icon
            const isActive = activePage === item.id
            return (
              <button
                key={item.id}
                type="button"
                onClick={() => handleNav(item.id)}
                className={`w-full flex items-center gap-2.5 px-3 py-2 rounded-md text-sm font-medium transition-colors ${
                  isActive
                    ? 'bg-[#EFF6FF] text-[#3B82F6]'
                    : 'text-[#64748B] hover:bg-slate-50 hover:text-[#1E293B]'
                }`}
              >
                <Icon className="w-4 h-4 shrink-0" />
                <span>{item.label}</span>
              </button>
            )
          })}
        </nav>

        <div className="p-4 border-t border-[#E2E8F0] text-xs text-[#64748B]">
          <p className="font-medium text-[#1E293B]">Backend Target</p>
          <p className="font-mono text-[11px] mt-0.5 truncate" title={getConfiguredBackendUrl()}>
            {getConfiguredBackendUrl()}
          </p>
        </div>
      </aside>
    </>
  )
}
