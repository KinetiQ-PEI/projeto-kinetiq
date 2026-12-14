// Fake data for the Bikes page, shaped like the v_bike_overview view (docs/data-model.md)
// and the Fleet Management API (PR #4). Bike IDs and zones match the Overview mocks; positions are used
// by the Live map.
import { zones } from './overview.js'

const DAY = 24 * 60 * 60 * 1000
const daysAgo = (n) => new Date(Date.now() - n * DAY).toISOString()
const zoneName = Object.fromEntries(zones.map((z) => [z.zoneId, z.name]))

// position: [latitude, longitude] inside the zone (see the zone bounds in overview.js); null if unknown.
function bike(bikeId, state, changedDaysAgo, batteryLevel, zoneCode, position, openTickets = 0) {
  return {
    bikeId,
    state,
    stateChangedAt: daysAgo(changedDaysAgo),
    batteryLevel,
    latitude: position?.[0] ?? null,
    longitude: position?.[1] ?? null,
    zoneCode,
    zoneName: zoneName[zoneCode] ?? null,
    openTickets,
  }
}

export const bikes = [
  bike('MB-2026-004', 'RETIRED', 272, null, null, null),
  bike('MB-2026-017', 'AVAILABLE', 1, 12, 'STATION_HUB', [40.6362, -8.6481]),
  bike('MB-2026-023', 'IN_USE', 0.02, 64, 'NORTH_CAMPUS', [40.6451, -8.6598]),
  bike('MB-2026-042', 'IN_USE', 0.01, 38, 'LIBRARY_HUB', [40.6436, -8.6497]),
  bike('MB-2026-055', 'IN_MAINTENANCE', 12, 81, 'STATION_HUB', [40.6348, -8.6459], 1),
  bike('MB-2026-061', 'IN_MAINTENANCE', 45, 0, 'SPORTS_HALL', [40.6371, -8.6612], 1),
  bike('MB-2026-074', 'AVAILABLE', 3, 92, 'LIBRARY_HUB', [40.6463, -8.6462]),
  bike('MB-2026-088', 'IN_USE', 0.03, 57, 'NORTH_CAMPUS', [40.6457, -8.6622]),
  bike('MB-2026-103', 'AVAILABLE', 2, 71, 'SPORTS_HALL', [40.6343, -8.6571]),
  // Registered but has never sent telemetry: listed on the Live map with "No position", not drawn.
  bike('MB-2026-110', 'AVAILABLE', 0.5, null, null, null),
  // GPS cold start: reports 0,0, which is not a valid position. Listed on the Live map with "No position", not drawn.
  bike('MB-2026-120', 'AVAILABLE', 0.2, 100, null, [0, 0]),
]

// Live map: how long before each request the fake positions were recorded (ms). Default 3 s; MB-2026-061
// has been silent for 3 h, so it shows as an old position ("Last seen 3 h ago", outline-only marker).
const POSITION_AGE_MS = { 'MB-2026-061': 3 * 60 * 60 * 1000 }
const DEFAULT_POSITION_AGE_MS = 3000
// Bikes in use drift a little (about 30 m) on each request, so the Live map shows its polling without the
// simulator. They stay inside their zone.
const DRIFT = 0.0003

/** A bike as GET /bikes returns it at `now`: `positionAt` set (null without a position), in-use bikes moved. */
export function withLivePosition(bike, now) {
  if (bike.latitude == null || bike.longitude == null) return { ...bike, positionAt: null }
  const positionAt = new Date(now - (POSITION_AGE_MS[bike.bikeId] ?? DEFAULT_POSITION_AGE_MS)).toISOString()
  if (bike.state !== 'IN_USE') return { ...bike, positionAt }
  const phase = Number(bike.bikeId.slice(-3)) // each bike moves on its own
  return {
    ...bike,
    positionAt,
    latitude: bike.latitude + DRIFT * Math.sin(now / 20000 + phase),
    longitude: bike.longitude + DRIFT * Math.cos(now / 20000 + phase),
  }
}

function step(bikeId, fromState, toState, event, actorRole, actorId, reason, changedDaysAgo) {
  return { bikeId, fromState, toState, event, actorRole, actorId, reason, occurredAt: daysAgo(changedDaysAgo) }
}

// State history (GET /bikes/{id}/transitions), most recent first per bike.
export const history = [
  step('MB-2026-061', 'AVAILABLE', 'IN_MAINTENANCE', 'SEND_TO_MAINTENANCE', 'SYSTEM', 'ml-module', 'Motor controller fault flagged by ML', 45),
  step('MB-2026-061', 'IN_MAINTENANCE', 'AVAILABLE', 'COMPLETE_REPAIR', 'MAINTENANCE_TECHNICIAN', 'tech-02', 'Battery pack replaced', 180),
  step('MB-2026-061', 'AVAILABLE', 'IN_MAINTENANCE', 'SEND_TO_MAINTENANCE', 'FLEET_OPERATOR', 'op-01', 'Battery not holding charge', 184),
  step('MB-2026-055', 'AVAILABLE', 'IN_MAINTENANCE', 'SEND_TO_MAINTENANCE', 'FLEET_OPERATOR', 'op-01', 'Brakes squeaking', 12),
  step('MB-2026-042', 'AVAILABLE', 'IN_USE', 'START_TRIP', 'RIDER', 'rider-118', null, 0.01),
  step('MB-2026-004', 'IN_MAINTENANCE', 'RETIRED', 'RETIRE', 'FLEET_OPERATOR', 'op-01', 'Frame cracked, not repairable', 272),
  step('MB-2026-004', 'AVAILABLE', 'IN_MAINTENANCE', 'SEND_TO_MAINTENANCE', 'MAINTENANCE_TECHNICIAN', 'tech-01', 'Frame damage after fall', 275),
]

// Copy of the Fleet Management transition table (BikeLifecycleStateMachine), used ONLY by the mocks.
// The real rules live in the backend: the UI always asks the API which events are allowed.
export const TRANSITIONS = [
  { from: 'AVAILABLE', event: 'START_TRIP', to: 'IN_USE', roles: ['RIDER', 'SYSTEM'] },
  { from: 'IN_USE', event: 'END_TRIP', to: 'AVAILABLE', roles: ['RIDER', 'SYSTEM'] },
  { from: 'AVAILABLE', event: 'SEND_TO_MAINTENANCE', to: 'IN_MAINTENANCE', roles: ['SYSTEM', 'FLEET_OPERATOR', 'MAINTENANCE_TECHNICIAN'] },
  { from: 'IN_MAINTENANCE', event: 'COMPLETE_REPAIR', to: 'AVAILABLE', roles: ['MAINTENANCE_TECHNICIAN'] },
  { from: 'AVAILABLE', event: 'RETIRE', to: 'RETIRED', roles: ['FLEET_OPERATOR'] },
  { from: 'IN_MAINTENANCE', event: 'RETIRE', to: 'RETIRED', roles: ['FLEET_OPERATOR', 'MAINTENANCE_TECHNICIAN'] },
]
