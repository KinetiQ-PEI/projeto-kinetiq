// The API's clock, as seen from this browser. Positions are stamped by the server side (positionAt), so their
// age must be measured with the server's time, not with a browser clock that may be minutes off.
// http.js records the Date header of every API response here.

/** Slack used while the server's time is unknown (mock data, or no Date header): the local clock may be off. */
export const CLOCK_TOLERANCE_MS = 30000
// A new offset this close to the last one is not worth telling the listeners about.
const NOTIFY_STEP_MS = 1000

let offsetMs = null // server time − local time, from the last response with a Date header
const listeners = new Set()

/**
 * Records the server's time from a response's Date header. `sentAt` and `receivedAt` are the local times the
 * request left and the response arrived: the server answered somewhere in between.
 */
export function recordServerDate(dateHeader, sentAt, receivedAt) {
  const server = Date.parse(dateHeader ?? '')
  if (Number.isNaN(server)) return
  // The header has whole seconds: +500 ms is the middle of that second.
  const next = server + 500 - (sentAt + receivedAt) / 2
  const changed = offsetMs == null || Math.abs(next - offsetMs) > NOTIFY_STEP_MS
  offsetMs = next
  if (changed) listeners.forEach((listener) => listener())
}

/** Now on the server's clock (ms); the local clock while the offset is unknown. */
export const serverNow = () => Date.now() + (offsetMs ?? 0)

/** Extra slack for ages: 0 once the server's time is known, CLOCK_TOLERANCE_MS before. */
export const clockTolerance = () => (offsetMs == null ? CLOCK_TOLERANCE_MS : 0)

/** Calls `listener` when the offset is first known or changes by more than a second. Returns the unsubscribe. */
export function onClockChange(listener) {
  listeners.add(listener)
  return () => listeners.delete(listener)
}
