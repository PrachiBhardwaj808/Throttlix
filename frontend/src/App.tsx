import { useState } from 'react'
import { Header } from './components/layout/Header'
import { Sidebar } from './components/layout/Sidebar'
import { ToastContainer } from './components/ui/ToastContainer'
import { TelemetryProvider } from './context/TelemetryContext'
import { AnalyticsPage } from './pages/AnalyticsPage'
import { ApiKeysPage } from './pages/ApiKeysPage'
import { DashboardPage } from './pages/DashboardPage'
import { PoliciesPage } from './pages/PoliciesPage'
import { TrafficLogsPage } from './pages/TrafficLogsPage'
import type { NavPage } from './types/throttlix'

function AppShell() {
  const [activePage, setActivePage] = useState<NavPage>('dashboard')
  const [mobileOpen, setMobileOpen] = useState(false)

  return (
    <div className="min-h-screen flex bg-[#F8FAFC] text-[#1E293B]">
      <Sidebar
        activePage={activePage}
        onSelectPage={setActivePage}
        mobileOpen={mobileOpen}
        onCloseMobile={() => setMobileOpen(false)}
      />

      <div className="flex-1 flex flex-col min-w-0">
        <Header activePage={activePage} onOpenMobileMenu={() => setMobileOpen(true)} />

        <main className="flex-1 p-4 lg:p-6 max-w-7xl w-full mx-auto">
          {activePage === 'dashboard' && <DashboardPage />}
          {activePage === 'api-keys' && <ApiKeysPage />}
          {activePage === 'policies' && <PoliciesPage />}
          {activePage === 'traffic-logs' && <TrafficLogsPage />}
          {activePage === 'analytics' && <AnalyticsPage />}
        </main>
      </div>

      <ToastContainer />
    </div>
  )
}

export function App() {
  return (
    <TelemetryProvider>
      <AppShell />
    </TelemetryProvider>
  )
}

export default App
