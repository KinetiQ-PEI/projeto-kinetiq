// What each role can do in the UI (RF24, RNF08).
// TODO (to confirm): align with the Keycloak roles and the Fleet Management state machine.
// 'dashboard:view': staff only. A rider (mobile app), or a token without a KinetiQ role (role null), gets the
// "No access to the dashboard" page instead of the pages.
const ROLE_PERMISSIONS = {
  FLEET_OPERATOR: ['dashboard:view', 'alerts:acknowledge', 'tickets:create'],
  MAINTENANCE_TECHNICIAN: ['dashboard:view', 'alerts:acknowledge', 'tickets:create', 'tickets:claim', 'tickets:resolve'],
  FLEET_ANALYST: ['dashboard:view'],
  RIDER: [],
}

export function can(user, permission) {
  return (ROLE_PERMISSIONS[user?.role] ?? []).includes(permission)
}
