import { Navigate, Route, Routes } from 'react-router-dom'
import AppLayout from './layouts/AppLayout.jsx'
import OverviewPage from './pages/OverviewPage.jsx'
import LiveMapPage from './pages/LiveMapPage.jsx'
import BikesPage from './pages/BikesPage.jsx'
import MaintenancePage from './pages/MaintenancePage.jsx'
import ReportsPage from './pages/ReportsPage.jsx'
import UsersModulesPage from './pages/UsersModulesPage.jsx'
import NoAccessPage from './pages/NoAccessPage.jsx'
import { can } from './data/permissions.js'
import { currentUser } from './services/session.js'

// One route per mockup (kinetiq-dashboard-mockups-a11y/*.html). Riders and tokens without a KinetiQ role
// get the "No access" page instead.
export default function App() {
  if (!can(currentUser, 'dashboard:view')) return <NoAccessPage user={currentUser} />

  return (
    <Routes>
      <Route element={<AppLayout />}>
        <Route index element={<OverviewPage />} />
        <Route path="live-map" element={<LiveMapPage />} />
        <Route path="bikes" element={<BikesPage />} />
        <Route path="bikes/:bikeId" element={<BikesPage />} />
        <Route path="maintenance" element={<MaintenancePage />} />
        <Route path="reports" element={<ReportsPage />} />
        <Route path="users-modules" element={<UsersModulesPage />} />
        <Route path="*" element={<Navigate to="/" replace />} />
      </Route>
    </Routes>
  )
}
