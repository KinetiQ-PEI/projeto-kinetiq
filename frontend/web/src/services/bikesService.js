// Bikes and their lifecycle (RF05, RF06, RF07).
// /bikes/{id}/state and /bikes/{id}/transitions already exist in Fleet Management (PR #4).
// GET /bikes (from the v_bike_overview view) is a proposal, to confirm with the backend.

import { usesMocks } from './config.js'
import { ApiError, fromMock, getJson, postJson } from './http.js'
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

const stateResponse = (bike, role) => ({
  bikeId: bike.bikeId,
  state: bike.state,
  stateChangedAt: bike.stateChangedAt,
  allowedEvents: mockAllowedEvents(bike.state, role),
})

/** Every bike with state, battery, zone and open tickets. */
export function listBikes() {
  return USE_MOCKS ? fromMock(store.bikes) : getJson('/bikes')
}

/** Current state and the events this role may request next (`allowedEvents`). */
export async function getBikeState(bikeId, role) {
  const path = `/bikes/${bikeId}/state?role=${role}`
  if (!USE_MOCKS) return getJson(path)
  return fromMock(stateResponse(findMockBike('GET', path, bikeId), role))
}

/** State history, most recent first. */
export async function getBikeTransitions(bikeId) {
  const path = `/bikes/${bikeId}/transitions`
  if (!USE_MOCKS) return getJson(path)
  findMockBike('GET', path, bikeId)
  const rows = store.history.filter((t) => t.bikeId === bikeId)
  return fromMock(rows.sort((a, b) => b.occurredAt.localeCompare(a.occurredAt)))
}

/**
 * Ask for a state change. Like the backend: 409 if the event is not possible from the current
 * state, 403 if the role may not request it. Returns the new state.
 */
export async function requestTransition(bikeId, { event, actorRole, actorId, reason }) {
  const path = `/bikes/${bikeId}/transitions`
  if (!USE_MOCKS) return postJson(path, { event, actorRole, actorId, reason })

  const bike = findMockBike('POST', path, bikeId)
  const transition = mock.TRANSITIONS.find((t) => t.from === bike.state && t.event === event)
  if (!transition) throw new ApiError('POST', path, 409)
  if (!transition.roles.includes(actorRole)) throw new ApiError('POST', path, 403)

  const occurredAt = new Date().toISOString()
  store.history.push({ bikeId, fromState: bike.state, toState: transition.to, event, actorRole, actorId, reason, occurredAt })
  Object.assign(bike, { state: transition.to, stateChangedAt: occurredAt })
  return fromMock(stateResponse(bike, actorRole))
}
