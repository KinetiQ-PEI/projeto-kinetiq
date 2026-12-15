// Bikes and their lifecycle (RF05, RF06, RF07).
// /bikes/{id}/state and /bikes/{id}/transitions already exist in Fleet Management (PR #4).
// GET /bikes (from the v_bike_overview view) is a proposal, to confirm with the backend.

import { usesMocks } from './config.js'
import { ApiError, fromMock, getJson, postJson } from './http.js'
import { currentUser } from './session.js'
import * as mock from '../data/mock/bikes.js'

const USE_MOCKS = usesMocks('bikes')

// Mock-only copy that transitions can change, so the UI behaves like the real service.
const store = { bikes: structuredClone(mock.bikes), history: structuredClone(mock.history) }

function findMockBike(method, path, bikeId) {
  const bike = store.bikes.find((b) => b.bikeId === bikeId)
  if (!bike) throw new ApiError(method, path, 404)
  return bike
}

const mockAllowedEvents = (state, role) =>
  mock.TRANSITIONS.filter((t) => t.from === state && t.roles.includes(role)).map((t) => t.event)

// /bikes/{id}/{resource}, with the ID encoded (it comes from the URL).
const bikePath = (bikeId, resource) => `/bikes/${encodeURIComponent(bikeId)}/${resource}`

const stateResponse = (bike, role) => ({
  bikeId: bike.bikeId,
  state: bike.state,
  stateChangedAt: bike.stateChangedAt,
  allowedEvents: mockAllowedEvents(bike.state, role),
})

/** Every bike with state, battery, position (latitude/longitude, positionAt), zone and open tickets. */
export function listBikes() {
  if (!USE_MOCKS) return getJson('/bikes')
  const now = Date.now()
  return fromMock(store.bikes.map((bike) => mock.withLivePosition(bike, now)))
}

/** Current state and the events the signed-in user's role may request next (`allowedEvents`). */
export async function getBikeState(bikeId) {
  const path = bikePath(bikeId, 'state')
  if (!USE_MOCKS) return getJson(path)
  return fromMock(stateResponse(findMockBike('GET', path, bikeId), currentUser.role))
}

/** State history, most recent first. */
export async function getBikeTransitions(bikeId) {
  const path = bikePath(bikeId, 'transitions')
  if (!USE_MOCKS) return getJson(path)
  findMockBike('GET', path, bikeId)
  // Same shape as the backend TransitionHistoryItem (the store keeps bikeId only to filter).
  const rows = store.history
    .filter((t) => t.bikeId === bikeId)
    .map(({ fromState, toState, event, actorRole, actorId, reason, occurredAt }) => ({
      fromState,
      toState,
      event,
      actorRole,
      actorId,
      reason,
      occurredAt,
    }))
  return fromMock(rows.sort((a, b) => b.occurredAt.localeCompare(a.occurredAt)))
}

/**
 * Ask for a state change, on behalf of the signed-in user (the API takes the role and id from the token).
 * Like the backend: 409 if the event is not possible from the current state, 403 if the role may not request
 * it. Returns the new state. Ending a trip on a bike with an open ticket sends it straight to IN_MAINTENANCE
 * (the backend does both in one transaction).
 */
export async function requestTransition(bikeId, { event, reason }) {
  const path = bikePath(bikeId, 'transitions')
  if (!USE_MOCKS) return postJson(path, { event, reason })

  const { role: actorRole, id: actorId } = currentUser
  const bike = findMockBike('POST', path, bikeId)
  const transition = mock.TRANSITIONS.find((t) => t.from === bike.state && t.event === event)
  if (!transition) throw new ApiError('POST', path, 409)
  if (!transition.roles.includes(actorRole)) throw new ApiError('POST', path, 403)

  const now = Date.now()
  applyMockTransition(bike, { toState: transition.to, event, actorRole, actorId, reason, occurredAt: new Date(now).toISOString() })
  if (event === 'END_TRIP' && bike.openTickets > 0) {
    // 1 ms later, so the history stays in order.
    applyMockTransition(bike, {
      toState: 'IN_MAINTENANCE',
      event: 'SEND_TO_MAINTENANCE',
      actorRole: 'SYSTEM',
      actorId: 'maintenance-ticket',
      reason: 'Open maintenance ticket',
      occurredAt: new Date(now + 1).toISOString(),
    })
  }
  return fromMock(stateResponse(bike, actorRole))
}

function applyMockTransition(bike, { toState, event, actorRole, actorId, reason, occurredAt }) {
  store.history.push({ bikeId: bike.bikeId, fromState: bike.state, toState, event, actorRole, actorId, reason, occurredAt })
  Object.assign(bike, { state: toState, stateChangedAt: occurredAt })
}

/**
 * MOCK ONLY: count a ticket opened by the maintenance mock, so the bike list shows it.
 * The real API counts open tickets itself, so this does nothing when bikes use the API.
 */
export function addMockOpenTicket(bikeId) {
  const bike = store.bikes.find((b) => b.bikeId === bikeId)
  if (USE_MOCKS && bike) bike.openTickets += 1
}

/** MOCK ONLY: the opposite of addMockOpenTicket, when the maintenance mock resolves a ticket. */
export function resolveMockTicket(bikeId) {
  const bike = store.bikes.find((b) => b.bikeId === bikeId)
  if (USE_MOCKS && bike && bike.openTickets > 0) bike.openTickets -= 1
}
