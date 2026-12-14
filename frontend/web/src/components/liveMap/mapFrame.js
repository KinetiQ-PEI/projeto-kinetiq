// The area the Live map drawing shows, shared by the drawing and the page (so both agree on which bikes
// fit on the map and which are listed as "Outside the map area").

// Smallest span of the frame (degrees, about 200 m), so one bike alone does not divide by zero.
const MIN_SPAN = 0.002
// Margin around the frame, in % of the drawing.
const MARGIN = 4

const boxOfBike = (b) => ({ south: b.latitude, north: b.latitude, west: b.longitude, east: b.longitude })

/**
 * The rectangle the drawing shows: the zones when there are any (a bike with a wrong position, e.g. 0,0 from
 * a GPS cold start, must not shrink the campus to a dot), otherwise the bikes. Null when there is neither.
 */
export function frameOf(zones, bikes) {
  const zoneBoxes = zones.filter((z) => z.bounds).map((z) => z.bounds)
  const boxes = zoneBoxes.length > 0 ? zoneBoxes : bikes.map(boxOfBike)
  if (boxes.length === 0) return null
  const frame = {
    south: Math.min(...boxes.map((b) => b.south)),
    west: Math.min(...boxes.map((b) => b.west)),
    north: Math.max(...boxes.map((b) => b.north)),
    east: Math.max(...boxes.map((b) => b.east)),
  }
  const padLat = Math.max(0, MIN_SPAN - (frame.north - frame.south)) / 2
  const padLng = Math.max(0, MIN_SPAN - (frame.east - frame.west)) / 2
  return { south: frame.south - padLat, north: frame.north + padLat, west: frame.west - padLng, east: frame.east + padLng }
}

/** Latitude/longitude -> % of the drawing (left, top), with a margin around the frame. */
export function project(frame, lat, lng) {
  const scale = (v) => MARGIN + v * (100 - 2 * MARGIN)
  return {
    left: scale((lng - frame.west) / (frame.east - frame.west)),
    top: scale((frame.north - lat) / (frame.north - frame.south)),
  }
}

/** True when the bike falls inside the drawing (the frame plus its margin). */
export function isOnDrawing(frame, bike) {
  if (!frame) return false
  const { left, top } = project(frame, bike.latitude, bike.longitude)
  return left >= 0 && left <= 100 && top >= 0 && top <= 100
}
