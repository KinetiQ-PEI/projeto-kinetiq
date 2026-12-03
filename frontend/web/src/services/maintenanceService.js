// Maintenance tickets (RF07, RF11).
// TODO (to confirm with the backend team): endpoint paths are a proposal.

import { usesMocks } from './config.js'
import { postJson } from './http.js'
import { addMockOpenTicket, requestTransition } from './bikesService.js'
import { currentUser } from './session.js'

const USE_MOCKS = usesMocks('maintenance')

/**
 * Open a maintenance ticket, optionally from an alert. The bike moves to IN_MAINTENANCE right away
 * (Fleet Management does the transition), so the UI must ask for confirmation first (RNF05).
 */
export async function createMaintenanceTicket({ bikeId, reason, alertId = null }) {
  if (!USE_MOCKS) return postJson('/maintenance-tickets', { alertId, bikeId, reason })
  // Mock: do what the backend does, so the bike list agrees. A 403/409 from the transition fails the ticket.
  await requestTransition(bikeId, { event: 'SEND_TO_MAINTENANCE', actorRole: currentUser.role, actorId: currentUser.id, reason })
  addMockOpenTicket(bikeId)
  return null
}
