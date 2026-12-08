import { LogOut } from 'lucide-react'
import StatusScreen from '../components/StatusScreen.jsx'
import { ACTOR_ROLES } from '../data/lifecycle.js'
import { signOut } from '../services/auth.js'

// Shown instead of the pages to a signed-in user who may not use the dashboard: a rider (they use the mobile
// app), or a token with no KinetiQ role or more than one (the API would refuse every request with 403).
export default function NoAccessPage({ user }) {
  const roleLabel = ACTOR_ROLES[user.role]

  return (
    <StatusScreen title="No access to the dashboard">
      <p>
        You are signed in as <strong>{user.name}</strong>
        {roleLabel && ` (${roleLabel})`}.
      </p>
      <p>
        {user.role === 'RIDER'
          ? 'The dashboard is for fleet operators, maintenance technicians and fleet analysts. Riders use the KinetiQ mobile app.'
          : 'Your account needs exactly one of these roles: Fleet operator, Technician or Fleet analyst. Ask an administrator to set it.'}
      </p>
      <button type="button" className="button button--primary" onClick={() => signOut()}>
        <LogOut size={16} aria-hidden="true" />
        Sign out
      </button>
    </StatusScreen>
  )
}
