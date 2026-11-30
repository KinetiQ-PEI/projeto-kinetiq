import { useParams, useSearchParams } from 'react-router-dom'
import PageHeader from '../components/PageHeader.jsx'
import DataState from '../components/DataState.jsx'
import BikeFilters from '../components/bikes/BikeFilters.jsx'
import BikesTable from '../components/bikes/BikesTable.jsx'
import useAsync from '../hooks/useAsync.js'
import { listBikes } from '../services/bikesService.js'
import './BikesPage.css'

// Zones that appear in the list, for the zone filter (no extra request).
function zonesOf(bikes) {
  const byCode = new Map(bikes.filter((b) => b.zoneCode).map((b) => [b.zoneCode, b.zoneName]))
  return [...byCode].map(([code, name]) => ({ code, name })).sort((a, b) => a.name.localeCompare(b.name))
}

function applyFilters(bikes, { q, state, zone }) {
  const query = q.trim().toUpperCase()
  return bikes.filter(
    (b) => (!query || b.bikeId.includes(query)) && (!state || b.state === state) && (!zone || b.zoneCode === zone),
  )
}

// Mockup: bikes.html · Requirements: RF05, RF06, RF07, RNF02
// Routes: /bikes, /bikes/:bikeId. Filters live in the URL (?q=&state=&zone=), so links such as
// /bikes?state=IN_MAINTENANCE from the Overview open the list already filtered.
export default function BikesPage() {
  const { bikeId } = useParams()
  const [params, setParams] = useSearchParams()
  const { status, data: bikes, reload } = useAsync(listBikes)

  const filters = { q: params.get('q') ?? '', state: params.get('state') ?? '', zone: params.get('zone') ?? '' }
  const hasFilters = Boolean(filters.q || filters.state || filters.zone)

  function setFilter(key, value) {
    setParams(
      (current) => {
        const next = new URLSearchParams(current)
        if (value) next.set(key, value)
        else next.delete(key)
        return next
      },
      { replace: true },
    )
  }

  const visible = bikes ? applyFilters(bikes, filters) : []

  return (
    <>
      <PageHeader title="Bikes" subtitle={bikes && `${bikes.length} bikes in the fleet`} />

      <DataState status={status} hasData={Boolean(bikes)} onRetry={reload}>
        {bikes && (
          <section aria-label="Bike list" className="card bikes-page__list">
            <BikeFilters filters={filters} zones={zonesOf(bikes)} onChange={setFilter} />

            {visible.length > 0 ? (
              <BikesTable bikes={visible} selectedId={bikeId} linkSearch={params.toString()} />
            ) : (
              <p className="table-empty">
                No bikes match these filters.{' '}
                <button type="button" className="link-button" onClick={() => setParams({}, { replace: true })}>
                  Clear filters
                </button>
              </p>
            )}

            <p className="bikes-page__count" role="status">
              Showing {visible.length} of {bikes.length}
              {hasFilters && ' (filtered)'}
            </p>
          </section>
        )}
      </DataState>
    </>
  )
}
