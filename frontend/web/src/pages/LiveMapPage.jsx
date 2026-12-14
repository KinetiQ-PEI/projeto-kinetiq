import { Link, useSearchParams } from 'react-router-dom'
import PageHeader from '../components/PageHeader.jsx'
import LiveIndicator from '../components/LiveIndicator.jsx'
import CardState, { LoadError } from '../components/CardState.jsx'
import Card from '../components/Card.jsx'
import SelectField from '../components/SelectField.jsx'
import StateBadge from '../components/StateBadge.jsx'
import BikesTable from '../components/bikes/BikesTable.jsx'
import MapDrawing, { MapLegend } from '../components/liveMap/MapDrawing.jsx'
import { hasPosition, isStale, positionLabel } from '../components/liveMap/position.js'
import { frameOf, isOnDrawing } from '../components/liveMap/mapFrame.js'
import useAsync from '../hooks/useAsync.js'
import usePolling from '../hooks/usePolling.js'
import useNow from '../hooks/useNow.js'
import { listBikes } from '../services/bikesService.js'
import { getZones } from '../services/overviewService.js'
import { onClockChange, serverNow } from '../services/clock.js'
import './LiveMapPage.css'

// Until the WebSocket Service exists (RF04), the bikes are polled every 5 s (the simulator sends every 2 s).
const REFRESH_MS = 5000
// Three missed refreshes in a row: the indicator turns amber (RNF04).
// How often the ages of the positions are worked out again ("Last seen …"), with or without new data.
const CLOCK_TICK_MS = 5000
const LIVE_STALE_AFTER_MS = 3 * REFRESH_MS
const ALL_ZONES = ''

// Retired bikes have left the fleet and the live map (as the Retire confirmation says). Only this page hides
// them: the Bikes page still lists them.
const inFleet = (bike) => bike.state !== 'RETIRED'

// The bike asked for with ?bike=: where it is, or why it is not on the map.
function LocatedBike({ bikeId, bike, hiddenByFilter, outsideMap, now }) {
  return (
    <Card title="Located bike" className="live-map__located">
      {!bike && <p className="table-empty">Bike {bikeId} was not found.</p>}
      {bike && (
        <>
          <p className="live-map__located-id">
            <Link to={`/bikes/${bike.bikeId}`} className="bike-id">
              {bike.bikeId}
            </Link>
            <StateBadge state={bike.state} />
          </p>
          {!inFleet(bike) ? (
            <p className="table-empty">This bike is retired, so it is not on the live map.</p>
          ) : hasPosition(bike) ? (
            <dl className="live-map__facts">
              <div>
                <dt>Zone</dt>
                <dd>{bike.zoneName ?? '—'}</dd>
              </div>
              <div>
                <dt>Battery</dt>
                <dd>{bike.batteryLevel == null ? '—' : `${bike.batteryLevel}%`}</dd>
              </div>
              <div>
                <dt>Position</dt>
                <dd>
                  {bike.latitude.toFixed(4)}, {bike.longitude.toFixed(4)}
                </dd>
              </div>
              <div>
                <dt>Last update</dt>
                <dd className={isStale(bike, now) ? 'live-map__stale' : undefined}>{positionLabel(bike, now)}</dd>
              </div>
            </dl>
          ) : (
            <p className="table-empty">This bike has no known position, so it is not on the map.</p>
          )}
          {outsideMap && <p className="table-empty">Its position is outside the map area, so it is not drawn.</p>}
          {hiddenByFilter && <p className="table-empty">It is hidden by the zone filter.</p>}
        </>
      )}
    </Card>
  )
}

// Mockup: live-map.html · Requirements: RF17, RNF02, RNF04, RNF06 (list alternative), RNF12 (zone filter)
// Route: /live-map?bike=MB-2026-042 (from "Locate on map") highlights that bike; ?zone= filters by zone.
// The bikes and the zones load and fail on their own: without the zones the map still shows the bikes.
// The map is a schematic drawing until the team picks a map library.
export default function LiveMapPage() {
  const bikes = useAsync(listBikes)
  const zones = useAsync(getZones)
  const [params, setParams] = useSearchParams()
  const bikeId = params.get('bike')?.toUpperCase() ?? null

  // Polling keeps the last data if a request fails: it never moves focus or announces. Each poll waits for
  // a request still on its way (poll(), never cancelled), and the next poll starts REFRESH_MS after this one
  // ends, so a slow API gets no pile of requests. The zones hardly change, so they are only asked again while
  // they have never loaded.
  usePolling(() => Promise.all([bikes.poll(), zones.data == null && zones.poll()]), REFRESH_MS)

  // Every zone is drawn; only hubs are filters (bikes belong to a hub, not to the operating area or a
  // restricted zone). Any other ?zone= counts as no filter, so the select and the list always agree.
  const zoneList = zones.data ?? []
  const hubs = zoneList.filter((z) => z.kind === 'HUB')
  const zoneParam = params.get('zone') ?? ALL_ZONES
  const zone = hubs.some((z) => z.zoneId === zoneParam) ? zoneParam : ALL_ZONES
  // A clock that keeps going: if the API stops answering, the positions on screen get older and turn into
  // "Last seen …" instead of staying "Just now" (the time of the last good load would stand still). It is the
  // server's clock (Date header of the API responses), so a browser clock that is off does not age them.
  const now = useNow(CLOCK_TICK_MS, serverNow, onClockChange)

  const fleet = (bikes.data ?? []).filter(inFleet)
  const inZone = (b) => !zone || b.zoneCode === zone
  // hasPosition only takes valid positions: 0,0 (GPS without a fix) or out-of-range coordinates are "No position".
  const onMap = fleet.filter(hasPosition)
  // The map waits for the zones the first time they load: framing it by the bikes meanwhile would make it jump.
  // Only if the zones fail does it fall back to the bikes.
  const zonesPending = zones.data == null && zones.status === 'loading'
  // Same frame as the drawing: a position outside it (e.g. a bike left in another town) is not drawn, and the
  // list says "Outside the map area". No frame yet (zones still loading): nothing is marked as outside.
  const frame = zonesPending ? null : frameOf(zoneList, onMap)
  const outside = new Set(frame ? onMap.filter((b) => !isOnDrawing(frame, b)).map((b) => b.bikeId) : [])
  const visible = onMap.filter((b) => !outside.has(b.bikeId) && inZone(b))
  const listed = fleet.filter(inZone)
  const located = bikeId && bikes.data?.find((b) => b.bikeId === bikeId)
  const locatedOutside = Boolean(located && outside.has(located.bikeId))

  function setZone(value) {
    setParams(
      (current) => {
        const next = new URLSearchParams(current)
        if (value) next.set('zone', value)
        else next.delete('zone')
        return next
      },
      { replace: true },
    )
  }

  return (
    <>
      <PageHeader
        eyebrow="Fleet positions"
        title="Live map"
        subtitle={bikes.data && `${onMap.length} ${onMap.length === 1 ? 'bike' : 'bikes'} with a known position`}
        actions={
          <>
            <LiveIndicator updatedAt={bikes.updatedAt} staleAfterMs={LIVE_STALE_AFTER_MS} />
            {zones.data == null && zones.status === 'error' ? (
              <LoadError what="the zones" error={zones.error} onRetry={zones.reload} />
            ) : (
              <SelectField
                label="Zone"
                value={zone}
                onChange={setZone}
                minWidth={160}
                disabled={zones.data == null}
                options={[{ value: ALL_ZONES, label: 'All zones' }, ...hubs.map((z) => ({ value: z.zoneId, label: z.name }))]}
              />
            )}
          </>
        }
      />

      <CardState resource={bikes} title="Map" what="the bike positions">
        {(_, notice) => (
          <>
            <div className={bikeId ? 'live-map__row has-located' : 'live-map__row'}>
              <Card title="Map" meta="Schematic map" notice={notice}>
                {zones.data == null && zones.status === 'error' && (
                  <p className="table-empty">The zones could not be loaded: only the bikes are drawn.</p>
                )}
                {zonesPending ? (
                  <p role="status" className="loading-text">
                    Loading the map…
                  </p>
                ) : (
                  <>
                    <MapDrawing zones={zoneList} bikes={visible} selectedId={bikeId} now={now} />
                    <MapLegend />
                  </>
                )}
              </Card>
              {bikeId && (
                <LocatedBike
                  bikeId={bikeId}
                  bike={located}
                  now={now}
                  outsideMap={locatedOutside}
                  hiddenByFilter={Boolean(
                    located && inFleet(located) && hasPosition(located) && !locatedOutside && !visible.includes(located),
                  )}
                />
              )}
            </div>

            <Card title="Bike list" meta={<span role="status">{visible.length} bikes on the map</span>}>
              {listed.length > 0 ? (
                <BikesTable bikes={listed} selectedId={bikeId} positionsNow={now} outsideMap={outside} />
              ) : (
                <p className="table-empty">No bikes in this zone.</p>
              )}
            </Card>
          </>
        )}
      </CardState>
    </>
  )
}
