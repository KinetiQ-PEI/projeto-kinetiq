// The signed-in user.
// TODO: read from the Keycloak token once authentication is wired (RF24). Until then, VITE_DEV_ROLE picks a
// fake user for development (see .env.example). This is the only file that changes when Keycloak arrives.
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

export const currentUser = devUser()
