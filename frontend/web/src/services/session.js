// The signed-in user: { id, name, initials, role }. Pages read `currentUser` and check it with can()
// (data/permissions.js).
//
// With Keycloak it comes from the access token: id = sub (the same id the API stores, e.g. a ticket's
// assignedTo), role = the user's one KinetiQ role in realm_access.roles (null if there is none or more than
// one, as the API then refuses every request). With only mocks, VITE_DEV_ROLE picks a fake user instead.
import { ACTOR_ROLES } from '../data/lifecycle.js'
import { authEnabled, tokenClaims } from './auth.js'

const KINETIQ_ROLES = Object.keys(ACTOR_ROLES)

const DEV_USERS = {
  FLEET_OPERATOR: { id: 'op-01', name: 'Rita Almeida', initials: 'RA', role: 'FLEET_OPERATOR' },
  // The same technician as in the maintenance tickets mock.
  MAINTENANCE_TECHNICIAN: { id: 'tech-01', name: 'Tiago Ferreira', initials: 'TF', role: 'MAINTENANCE_TECHNICIAN' },
}

function devUser() {
  const role = (import.meta.env.VITE_DEV_ROLE ?? '').trim() || 'FLEET_OPERATOR'
  if (!DEV_USERS[role]) {
    console.warn(`Unknown VITE_DEV_ROLE "${role}": using FLEET_OPERATOR.`)
    return DEV_USERS.FLEET_OPERATOR
  }
  return DEV_USERS[role]
}

const initial = (text) => (text ? text.trim().charAt(0).toUpperCase() : '')

function userFromToken(claims) {
  const roles = (claims.realm_access?.roles ?? []).filter((role) => KINETIQ_ROLES.includes(role))
  const fullName = [claims.given_name, claims.family_name].filter(Boolean).join(' ')
  const name = fullName || claims.preferred_username || 'Signed-in user'
  const initials =
    initial(claims.given_name) + initial(claims.family_name) || name.slice(0, 2).toUpperCase()
  return { id: claims.sub, name, initials, role: roles.length === 1 ? roles[0] : null }
}

/** Set by startSession(), before the app is mounted. */
export let currentUser = null

/** Read the user from the token (after initAuth) or from VITE_DEV_ROLE. */
export function startSession() {
  currentUser = authEnabled ? userFromToken(tokenClaims() ?? {}) : devUser()
}
