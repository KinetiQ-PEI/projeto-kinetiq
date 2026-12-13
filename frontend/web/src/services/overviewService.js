// Data for the Overview page (RF09, RF18), Fleet Management (overview package, KIQ-50).
// Pages import from here, never from data/mock directly: when the backend exists,
// only this file changes.
//
// The API sends the same shapes as the mocks, except that `avgTripMinutes` is null when no trip ended in
// the last 7 days, and /zones/stats also has a row per restricted zone (the mock only has the hubs).

import { usesMocks } from './config.js'
import { fromMock, getJson } from './http.js'
import * as mock from '../data/mock/overview.js'

const USE_MOCKS = usesMocks('overview')

/** Fleet name, registered bikes and counts per state (RF06). */
export function getFleetSummary() {
  return USE_MOCKS ? fromMock(mock.fleet) : getJson('/fleet/summary')
}

/** Active trips, change vs. 24 h ago and average trip duration over 7 days, or null (RF09). */
export function getKpis() {
  return USE_MOCKS ? fromMock(mock.kpis) : getJson('/fleet/kpis')
}

/** Geographic zones (RF26), with `kind` and `bounds`. */
export function getZones() {
  return USE_MOCKS ? fromMock(mock.zones) : getJson('/zones')
}

/** Bikes per zone and state (retired bikes do not count). */
export function getZoneStats() {
  return USE_MOCKS ? fromMock(mock.zoneStats) : getJson('/zones/stats')
}

// Not in the API yet (GET /fleet/usage/hourly and GET /fleet/shifts): always sample data, even with the
// overview area on the API. The page shows a "Sample data" note while these are true. When an endpoint
// exists, use `USE_MOCKS ? fromMock(...) : getJson(...)` like above and set its flag to `USE_MOCKS`.
export const HOURLY_USAGE_IS_SAMPLE = true
export const SHIFTS_ARE_SAMPLE = true

/** Bikes in use per hour for one day. */
export function getHourlyUsage() {
  return fromMock(mock.hourlyUsage)
}

/** Shift filter options. */
export function getShifts() {
  return fromMock(mock.shifts)
}
