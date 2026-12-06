import { Link, useSearchParams } from 'react-router-dom'
import PageHeader from '../components/PageHeader.jsx'
import DraftNotice from '../components/DraftNotice.jsx'
import DataState from '../components/DataState.jsx'
import Card from '../components/Card.jsx'
import SelectField from '../components/SelectField.jsx'
import StateBadge from '../components/StateBadge.jsx'
import BikesTable from '../components/bikes/BikesTable.jsx'
import MapDrawing, { MapLegend } from '../components/liveMap/MapDrawing.jsx'
import useAsync from '../hooks/useAsync.js'
import { listBikes } from '../services/bikesService.js'
import { getZones } from '../services/overviewService.js'
import './LiveMapPage.css'

const ALL_ZONES = ''

async function loadMap() {
  const [bikes, zones] = await Promise.all([listBikes(), getZones()])
  return { bikes, zones }
}

const hasPosition = (b) => b.latitude != null && b.longitude != null

// The bike asked for with ?bike=: where it is, or why it is not on the map.
function LocatedBike({ bikeId, bike, hiddenByFilter }) {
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
          {hasPosition(bike) ? (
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
            </dl>
          ) : (
            <p className="table-empty">This bike has no known position, so it is not on the map.</p>
          )}
          {hiddenByFilter && <p className="table-empty">It is hidden by the zone filter.</p>}
        </>
      )}
    </Card>
  )
}

// Mockup: live-map.html · Requirements: RF17, RNF02, RNF06 (list alternative), RNF12 (zone filter)
// Route: /live-map?bike=MB-2026-042 (from "Locate on map") highlights that bike; ?zone= filters by zone.
// DRAFT: a static drawing stands in for the real map until the team picks a map library.
export default function LiveMapPage() {
  const { status, data, reload } = useAsync(loadMap)
  const [params, setParams] = useSearchParams()
  const bikeId = params.get('bike')?.toUpperCase() ?? null

  // Every zone is drawn; only hubs are filters (bikes belong to a hub, not to the operating area or a
  // restricted zone). Any other ?zone= counts as no filter, so the select and the list always agree.
  const zones = data?.zones ?? []
  const hubs = zones.filter((z) => z.kind === 'HUB')
  const zoneParam = params.get('zone') ?? ALL_ZONES
  const zone = hubs.some((z) => z.zoneId === zoneParam) ? zoneParam : ALL_ZONES
  const onMap = (data?.bikes ?? []).filter(hasPosition)
  const visible = onMap.filter((b) => !zone || b.zoneCode === zone)
  const located = bikeId && data?.bikes.find((b) => b.bikeId === bikeId)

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
        subtitle={data && `${onMap.length} bikes with a known position`}
        actions={
          data && (
            <SelectField
              label="Zone"
              value={zone}
              onChange={setZone}
              minWidth={160}
              options={[{ value: ALL_ZONES, label: 'All zones' }, ...hubs.map((z) => ({ value: z.zoneId, label: z.name }))]}
            />
          )
        }
      />
      <DraftNotice />

      <DataState status={status} hasData={Boolean(data)} onRetry={reload}>
        {data && (
          <>
            <div className={bikeId ? 'live-map__row has-located' : 'live-map__row'}>
              <Card title="Map" meta="Schematic drawing · not to scale">
                <MapDrawing zones={zones} bikes={visible} selectedId={bikeId} />
                <MapLegend />
              </Card>
              {bikeId && (
                <LocatedBike
                  bikeId={bikeId}
                  bike={located}
                  hiddenByFilter={Boolean(located && hasPosition(located) && !visible.includes(located))}
                />
              )}
            </div>

            <Card title="Bike list" meta={<span role="status">{visible.length} bikes on the map</span>}>
              {visible.length > 0 ? (
                <BikesTable bikes={visible} selectedId={bikeId} />
              ) : (
                <p className="table-empty">No bikes with a known position in this zone.</p>
              )}
            </Card>
          </>
        )}
      </DataState>
    </>
  )
}
