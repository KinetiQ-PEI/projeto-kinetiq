// Maintenance tickets (RF07, RF08, RF11; UC05–UC07), Fleet Management PR #15.

import { usesMocks } from './config.js'
import { ApiError, fromMock, getJson, postJson } from './http.js'
import { addMockOpenTicket, getBikeState, requestTransition } from './bikesService.js'
import { currentUser } from './session.js'
import * as mock from '../data/mock/maintenance.js'
import { openAlerts as mockAlerts } from '../data/mock/overview.js'

const USE_MOCKS = usesMocks('maintenance')

// Mock-only copy, so a ticket opened from the Overview or Bikes shows up on the Maintenance page.
const store = structuredClone(mock.tickets)

/** Every ticket (open, claimed and resolved), shaped like maintenance_tickets. */
export function listTickets() {
  return USE_MOCKS ? fromMock(store) : getJson('/maintenance-tickets')
}

const CAN_OPEN_TICKETS = ['FLEET_OPERATOR', 'MAINTENANCE_TECHNICIAN', 'SYSTEM']

/**
 * Open a maintenance ticket, optionally from an alert, and return it (with its `code`). What happens to
 * the bike depends on its state: AVAILABLE goes to IN_MAINTENANCE right away; IN_USE stays in use and goes
 * to IN_MAINTENANCE when the trip ends; IN_MAINTENANCE stays. RETIRED → 409. The UI asks first (RNF05).
 */
export async function createMaintenanceTicket({ bikeId, reason, alertId = null }) {
  const path = '/maintenance-tickets'
  if (!USE_MOCKS) {
    return postJson(path, { bikeId, alertId, reason, actorRole: currentUser.role, actorId: currentUser.id })
  }

  // Mock: the same rules and order as MaintenanceService.open, so the bike list agrees.
  if (!CAN_OPEN_TICKETS.includes(currentUser.role)) throw new ApiError('POST', path, 403)
  const { state } = await getBikeState(bikeId, currentUser.role)
  if (state === 'RETIRED') throw new ApiError('POST', path, 409)

  // Like the backend: an alert gives the source, severity and title; otherwise the operator's reason.
  const alert = alertId ? mockAlerts.find((a) => a.alertId === alertId) : null
  const source = alert ? (alert.alertType === 'ML_ANOMALY' ? 'ML_ANOMALY' : 'RULE') : 'OPERATOR'
  const title = alert?.details || reason || 'Maintenance requested'
  const code = `T-${String(store.length + 1).padStart(4, '0')}`
  const ticket = { ...mock.newTicket(code, bikeId, source, alert?.severity ?? 'WARNING', title), alertId, details: reason }

  // The backend does this in one transaction: a failed transition leaves no ticket behind.
  if (state === 'AVAILABLE') {
    await requestTransition(bikeId, {
      event: 'SEND_TO_MAINTENANCE',
      actorRole: currentUser.role,
      actorId: currentUser.id,
      reason: 'Maintenance ticket opened',
    })
  }
  store.push(ticket)
  addMockOpenTicket(bikeId)
  return fromMock(ticket)
}
