import { timeAgo } from '../../utils/format.js'
import { clockTolerance } from '../../services/clock.js'

// Position rules of the Live map, shared by the map, the bike list and the "Located bike" card.

/** A position older than this (from the bike's own timestamp) is shown as "last seen". */
export const STALE_POSITION_MS = 60000

/**
 * A position the map can use: numeric latitude and longitude inside [-90, 90] and [-180, 180], and not 0,0
 * (what a GPS sends before it has a fix). Anything else counts as "No position".
 */
export function isValidPosition(bike) {
  const { latitude: lat, longitude: lng } = bike
  return (
    typeof lat === 'number' &&
    typeof lng === 'number' &&
    Number.isFinite(lat) &&
    Number.isFinite(lng) &&
    Math.abs(lat) <= 90 &&
    Math.abs(lng) <= 180 &&
    !(lat === 0 && lng === 0)
  )
}

/** On the map: a valid position (isValidPosition) and the time it was recorded (`positionAt`). */
export const hasPosition = (bike) => isValidPosition(bike) && bike.positionAt != null

/**
 * True when the last position is older than STALE_POSITION_MS at `now`, the current time on the server's clock
 * (serverNow() in clock.js). While the server's time is unknown, the local clock gets some slack.
 */
export function isStale(bike, now) {
  return hasPosition(bike) && now - Date.parse(bike.positionAt) > STALE_POSITION_MS + clockTolerance()
}

/** "No position", "Just now" or "Last seen 3 min ago". */
export function positionLabel(bike, now) {
  if (!hasPosition(bike)) return 'No position'
  if (!isStale(bike, now)) return 'Just now'
  return `Last seen ${timeAgo(Date.parse(bike.positionAt), now)}`
}
