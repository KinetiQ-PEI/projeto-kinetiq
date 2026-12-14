import { isValidPosition } from './position.js'

// The area the Live map drawing shows, shared by the drawing and the page (so both agree on which bikes
// fit on the map and which are listed as "Outside the map area").

// Smallest span of the frame (degrees, about 200 m), so one bike alone does not divide by zero.
const MIN_SPAN = 0.002
// Margin around the frame, in % of the drawing.
const MARGIN = 4
// Without zones, a position farther than this from the middle of the fleet (a bike left in another town) is
// not used to frame the map, so it cannot shrink the campus to a dot.
const MAX_FRAME_DISTANCE_KM = 50

const boxOfBike = (b) => ({ south: b.latitude, north: b.latitude, west: b.longitude, east: b.longitude })

function median(values) {
  const sorted = [...values].sort((a, b) => a - b)
  const middle = Math.floor(sorted.length / 2)
  return sorted.length % 2 ? sorted[middle] : (sorted[middle - 1] + sorted[middle]) / 2
}

// Great-circle distance (km) between two latitude/longitude points.
function distanceKm(lat1, lng1, lat2, lng2) {
  const rad = Math.PI / 180
  const dLat = (lat2 - lat1) * rad
  const dLng = (lng2 - lng1) * rad
  const h = Math.sin(dLat / 2) ** 2 + Math.cos(lat1 * rad) * Math.cos(lat2 * rad) * Math.sin(dLng / 2) ** 2
  return 2 * 6371 * Math.asin(Math.sqrt(h))
}

/**
 * The bikes used to frame the map when there are no zones: valid positions within MAX_FRAME_DISTANCE_KM of
 * the median position of the fleet (latitude and longitude medians, so a few far bikes do not move it). If
 * that leaves none (e.g. two bikes far apart), every valid position is used.
 */
function framingBikes(bikes) {
  const valid = bikes.filter(isValidPosition)
  if (valid.length < 3) return valid
  const lat = median(valid.map((b) => b.latitude))
  const lng = median(valid.map((b) => b.longitude))
  const near = valid.filter((b) => distanceKm(lat, lng, b.latitude, b.longitude) <= MAX_FRAME_DISTANCE_KM)
  return near.length > 0 ? near : valid
}

/**
 * The rectangle the drawing shows: the zones when there are any, otherwise the bikes with a valid position
 * near the rest of the fleet (framingBikes). Null when there is neither.
 */
export function frameOf(zones, bikes) {
  const zoneBoxes = zones.filter((z) => z.bounds).map((z) => z.bounds)
  const boxes = zoneBoxes.length > 0 ? zoneBoxes : framingBikes(bikes).map(boxOfBike)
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

/** True when the bike has a valid position that falls inside the drawing (the frame plus its margin). */
export function isOnDrawing(frame, bike) {
  if (!frame || !isValidPosition(bike)) return false
  const { left, top } = project(frame, bike.latitude, bike.longitude)
  return left >= 0 && left <= 100 && top >= 0 && top <= 100
}
