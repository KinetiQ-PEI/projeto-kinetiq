import { timeAgo } from '../../utils/format.js'
import { clockTolerance } from '../../services/clock.js'

// Position rules of the Live map, shared by the map, the bike list and the "Located bike" card.

/** A position older than this (from the bike's own timestamp) is shown as "last seen". */
export const STALE_POSITION_MS = 60000

/** On the map: coordinates and the time they were recorded (`positionAt`). */
export const hasPosition = (bike) => bike.latitude != null && bike.longitude != null && bike.positionAt != null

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
