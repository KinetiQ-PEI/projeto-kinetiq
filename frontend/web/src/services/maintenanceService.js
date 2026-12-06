// Maintenance tickets (RF07, RF08, RF11; UC05–UC07).
// TODO (to confirm with the backend team): endpoint paths are a proposal.

import { usesMocks } from './config.js'
import { fromMock, getJson, postJson } from './http.js'
import { addMockOpenTicket, requestTransition } from './bikesService.js'
import { currentUser } from './session.js'
import * as mock from '../data/mock/maintenance.js'

const USE_MOCKS = usesMocks('maintenance')

// Mock-only copy, so a ticket opened from the Overview or Bikes shows up on the Maintenance page.
const store = structuredClone(mock.tickets)

/** Every ticket (open, claimed and resolved), shaped like maintenance_tickets. */
export function listTickets() {
  return USE_MOCKS ? fromMock(store) : getJson('/maintenance-tickets')
}

/**
 * Open a maintenance ticket, optionally from an alert. The bike moves to IN_MAINTENANCE right away
 * (Fleet Management does the transition), so the UI must ask for confirmation first (RNF05).
 */
export async function createMaintenanceTicket({ bikeId, reason, alertId = null }) {
  if (!USE_MOCKS) return postJson('/maintenance-tickets', { alertId, bikeId, reason })
  // Mock: do what the backend does, so the bike list agrees. A 403/409 from the transition fails the ticket.
  await requestTransition(bikeId, { event: 'SEND_TO_MAINTENANCE', actorRole: currentUser.role, actorId: currentUser.id, reason })
  addMockOpenTicket(bikeId)
  // An operator opened it. The real API may take the severity from the alert (to confirm); the mock uses WARNING.
  const code = `T-${String(store.length + 1).padStart(4, '0')}`
  store.push({
    ...mock.newTicket(code, bikeId, 'OPERATOR', 'WARNING', reason || 'Sent to maintenance'),
    alertId,
  })
  return null
}
