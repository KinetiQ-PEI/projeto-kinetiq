import { useState } from 'react'
import { CircleCheck, CircleOff } from 'lucide-react'
import PageHeader from '../components/PageHeader.jsx'
import DraftNotice from '../components/DraftNotice.jsx'
import DataState from '../components/DataState.jsx'
import Card from '../components/Card.jsx'
import SegmentedControl from '../components/SegmentedControl.jsx'
import UnavailableAction from '../components/UnavailableAction.jsx'
import useAsync from '../hooks/useAsync.js'
import { ACTOR_ROLES } from '../data/lifecycle.js'
import { USER_STATUS } from '../data/users.js'
import { listModules, listUsers } from '../services/usersService.js'
import { timeAgo } from '../utils/format.js'
import ScrollRegion from '../components/ScrollRegion.jsx'
import './UsersModulesPage.css'

const ALL = 'all'
const ROLE_ORDER = ['FLEET_OPERATOR', 'MAINTENANCE_TECHNICIAN', 'FLEET_ANALYST', 'RIDER']

async function loadPage() {
  const [users, modules] = await Promise.all([listUsers(), listModules()])
  return { users, modules }
}

function UsersTable({ users }) {
  return (
    <ScrollRegion label="Users">
      <table className="data-table users-table">
        <caption className="sr-only">Users, with role, department, status and last activity</caption>
        <thead>
          <tr>
            <th scope="col">Name</th>
            <th scope="col">Role</th>
            <th scope="col">Department</th>
            <th scope="col">Status</th>
            <th scope="col">Last active</th>
          </tr>
        </thead>
        <tbody>
          {users.map((u) => (
            <tr key={u.id}>
              <th scope="row">
                <span className="users-table__name">{u.name}</span>
                <span className="users-table__email">{u.email}</span>
              </th>
              <td>{ACTOR_ROLES[u.role] ?? u.role}</td>
              <td>{u.department}</td>
              <td className={u.status === 'ACTIVE' ? undefined : 'users-table__pending'}>{USER_STATUS[u.status] ?? u.status}</td>
              <td>{u.lastActiveAt ? <time dateTime={u.lastActiveAt}>{timeAgo(Date.parse(u.lastActiveAt))}</time> : '—'}</td>
            </tr>
          ))}
        </tbody>
      </table>
    </ScrollRegion>
  )
}

function ModuleItem({ module }) {
  const Icon = module.enabled ? CircleCheck : CircleOff
  const audience = module.audience.map((role) => ACTOR_ROLES[role] ?? role).join(', ')
  return (
    <li className="card module-item">
      <h3 className="module-item__name">{module.name}</h3>
      <p className="module-item__description">{module.description}</p>
      <p className={`module-item__state ${module.enabled ? 'is-on' : ''}`}>
        <Icon size={16} aria-hidden="true" />
        <strong>{module.enabled ? 'On' : 'Off'}</strong>
      </p>
      <p className="module-item__audience">{module.enabled ? `Visible to ${audience}` : module.note}</p>
    </li>
  )
}

// Mockup: users-modules.html · Requirements: RF24, RF25 · UC04
// DRAFT: read-only. Inviting, editing users and switching modules come later.
export default function UsersModulesPage() {
  const { status, data, reload } = useAsync(loadPage)
  const [role, setRole] = useState(ALL)

  const users = data?.users ?? []
  const roleOptions = [
    { value: ALL, label: `All · ${users.length}` },
    ...ROLE_ORDER.map((r) => ({ value: r, label: `${ACTOR_ROLES[r]} · ${users.filter((u) => u.role === r).length}` })),
  ]
  const visible = users.filter((u) => role === ALL || u.role === role)

  return (
    <>
      <PageHeader
        eyebrow="Organization"
        title="Users & modules"
        subtitle="Who can use the Campus Aveiro fleet, and which services are switched on for it"
      />
      <DraftNotice />

      <DataState status={status} hasData={Boolean(data)} onRetry={reload}>
        {data && (
          <>
            <Card title="Users" action={<UnavailableAction>Invite user</UnavailableAction>}>
              <SegmentedControl label="Filter users by role" value={role} options={roleOptions} onChange={setRole} />
              <p className="users-modules__count" role="status">
                Showing {visible.length} of {users.length} users
              </p>
              <UsersTable users={visible} />
              <p className="users-modules__note">
                Sign-in and roles are managed by the identity service (Keycloak). Each role only sees the screens it is
                allowed to use.
              </p>
            </Card>

            <Card title="Modules" meta="Switching a module off hides it for every user in this organization">
              <ul className="users-modules__modules">
                {data.modules.map((m) => (
                  <ModuleItem key={m.key} module={m} />
                ))}
              </ul>
            </Card>
          </>
        )}
      </DataState>
    </>
  )
}
