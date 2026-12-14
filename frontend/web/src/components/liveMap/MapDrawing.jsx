import { BIKE_STATUS } from '../../data/bikeStatus.js'
import { isStale } from './position.js'
import { frameOf, isOnDrawing, project } from './mapFrame.js'
import './MapDrawing.css'

// Schematic campus map (no map library yet: the team has not chosen one). Zones and bikes are placed by
// latitude/longitude inside the rectangle of the zones (of the bikes when there are no zones, see mapFrame.js);
// a bike outside it is not drawn, and the page lists it as "Outside the map area". It is a picture only: the
// same bikes are in the table below it (RNF06), so markers are not focusable. A bike whose last position is
// old has an outline-only marker (not colour alone).

// Marker shape per state, so the state is not shown by colour alone (WCAG 1.4.1).
const SHAPES = { AVAILABLE: 'circle', IN_USE: 'triangle', IN_MAINTENANCE: 'diamond' }

// Zone style per kind (zones.kind). Drawing order: operating area at the back, restricted zones on top.
// Restricted zones are red and dashed, and their label says "Restricted", so colour is not the only cue.
const ZONE_KINDS = {
  OPERATING_AREA: { className: 'map-zone--operating', order: 0 },
  HUB: { className: 'map-zone--hub', order: 1 },
  RESTRICTED: { className: 'map-zone--restricted', order: 2 },
}
const zoneKind = (z) => ZONE_KINDS[z.kind] ?? ZONE_KINDS.HUB

function describe(zones, bikeCount, staleCount) {
  const area = zones.find((z) => z.kind === 'OPERATING_AREA')
  const hubs = zones.filter((z) => z.kind !== 'OPERATING_AREA' && z.kind !== 'RESTRICTED').length
  const restricted = zones.filter((z) => z.kind === 'RESTRICTED').map((z) => z.name)
  return [
    'Schematic campus map',
    area && `operating area ${area.name}`,
    zones.length > 0 ? `${hubs} zones` : 'zones not available',
    restricted.length > 0 && `restricted zone: ${restricted.join(', ')}`,
    `${bikeCount} bikes`,
    staleCount > 0 && `${staleCount} not seen for over a minute`,
  ]
    .filter(Boolean)
    .join(', ')
    .concat('. The bike list below has the same information.')
}

export function MapLegend() {
  return (
    <ul className="map-legend">
      {Object.entries(SHAPES).map(([state, shape]) => (
        <li key={state}>
          <span className={`map-marker map-marker--${shape}`} style={{ '--marker-color': BIKE_STATUS[state].color }} aria-hidden="true" />
          {BIKE_STATUS[state].label} ({shape})
        </li>
      ))}
      <li>
        <span className="map-marker map-marker--circle is-stale" style={{ '--marker-color': 'var(--color-text-subtle)' }} aria-hidden="true" />
        Not seen for over 1 min (outline only)
      </li>
      <li>
        <span className="map-drawing__ring map-drawing__ring--legend" aria-hidden="true" />
        Located bike (ring and label)
      </li>
      <li>
        <span className="map-legend__swatch map-zone--restricted" aria-hidden="true" />
        Restricted zone (red, dashed)
      </li>
      <li>
        <span className="map-legend__swatch map-legend__swatch--operating" aria-hidden="true" />
        Operating area (solid outline)
      </li>
    </ul>
  )
}

// `bikes` must all have a position (`frameOf` must get the same zones and bikes as the page); `now` is the
// current time (for the outline-only old positions).
export default function MapDrawing({ zones, bikes, selectedId, now }) {
  const located = zones.filter((z) => z.bounds).sort((a, b) => zoneKind(a).order - zoneKind(b).order)
  const frame = frameOf(located, bikes)
  if (!frame) return <p className="table-empty">Nothing to draw yet.</p>
  const drawn = bikes.filter((b) => isOnDrawing(frame, b))
  const staleCount = drawn.filter((b) => isStale(b, now)).length
  const at = (lat, lng) => {
    const { left, top } = project(frame, lat, lng)
    return { left: `${left}%`, top: `${top}%` }
  }

  return (
    <div
      className="map-drawing"
      role="img"
      aria-label={describe(located, drawn.length, staleCount)}
    >
      <svg viewBox="0 0 1000 640" preserveAspectRatio="none" aria-hidden="true" focusable="false">
        <rect width="1000" height="640" className="map-drawing__ground" />
        <path d="M0 320 C 250 310, 520 335, 1000 315" className="map-drawing__road" strokeWidth="18" />
        <path d="M500 0 C 515 200, 485 420, 505 640" className="map-drawing__road" strokeWidth="16" />
        <path d="M0 120 L 1000 150" className="map-drawing__road" strokeWidth="8" />
        <path d="M0 520 L 1000 490" className="map-drawing__road" strokeWidth="8" />
      </svg>

      {located.map((z) => {
        const topLeft = project(frame, z.bounds.north, z.bounds.west)
        const bottomRight = project(frame, z.bounds.south, z.bounds.east)
        return (
          <div
            key={z.zoneId}
            className={`map-drawing__zone ${zoneKind(z).className}`}
            aria-hidden="true"
            style={{
              left: `${topLeft.left}%`,
              top: `${topLeft.top}%`,
              width: `${bottomRight.left - topLeft.left}%`,
              height: `${bottomRight.top - topLeft.top}%`,
            }}
          >
            {z.kind !== 'OPERATING_AREA' && (
              <span className="map-drawing__zone-name">
                {z.name}
                {z.kind === 'RESTRICTED' && ' · Restricted'}
              </span>
            )}
          </div>
        )
      })}

      {drawn.map((b) => {
        const selected = b.bikeId === selectedId
        const stale = isStale(b, now)
        return (
          <span
            key={b.bikeId}
            className={`map-drawing__bike ${selected ? 'is-selected' : ''}`}
            style={at(b.latitude, b.longitude)}
            aria-hidden="true"
          >
            <span className={selected ? 'map-drawing__ring' : undefined}>
              <span
                className={`map-marker map-marker--${SHAPES[b.state] ?? 'circle'} ${stale ? 'is-stale' : ''}`}
                style={{ '--marker-color': BIKE_STATUS[b.state]?.color }}
              />
            </span>
            {selected && <span className="map-drawing__tag bike-id">{b.bikeId}</span>}
          </span>
        )
      })}
    </div>
  )
}
