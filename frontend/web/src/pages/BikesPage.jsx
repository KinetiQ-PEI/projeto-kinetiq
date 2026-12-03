import { useEffect, useRef } from 'react'
import { Navigate, useLocation, useParams, useSearchParams } from 'react-router-dom'
import PageHeader from '../components/PageHeader.jsx'
import DataState from '../components/DataState.jsx'
import BikeFilters from '../components/bikes/BikeFilters.jsx'
import BikesTable from '../components/bikes/BikesTable.jsx'
import BikeDetail from '../components/bikes/BikeDetail.jsx'
import useAsync from '../hooks/useAsync.js'
import { BIKE_STATUS } from '../data/bikeStatus.js'
import { listBikes } from '../services/bikesService.js'
import { currentUser } from '../services/session.js'
import './BikesPage.css'

// Zones that appear in the list, for the zone filter (no extra request). A zone without a name shows its code.
function zonesOf(bikes) {
  const byCode = new Map(bikes.filter((b) => b.zoneCode).map((b) => [b.zoneCode, b.zoneName]))
  return [...byCode].map(([code, name]) => ({ code, name: name ?? code })).sort((a, b) => a.name.localeCompare(b.name))
}

// Filters from the URL. An unknown state or zone counts as no filter, so the selects and the list always agree.
function readFilters(params, zones) {
  const state = params.get('state') ?? ''
  const zone = params.get('zone') ?? ''
  return {
    q: params.get('q') ?? '',
    state: Object.hasOwn(BIKE_STATUS, state) ? state : '',
    zone: zones.some((z) => z.code === zone) ? zone : '',
  }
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
  // Set by "Close" in the detail panel, so focus goes back to that bike in the list (WCAG 2.4.3).
  const focusBikeId = useLocation().state?.focusBikeId
  const listRef = useRef(null)
  const hasBikes = Boolean(bikes)

  // Runs once the list is on screen. If the bike is no longer listed (e.g. it left the current filter),
  // focus goes to the list itself instead of being lost.
  useEffect(() => {
    if (!focusBikeId || !hasBikes) return
    const list = listRef.current
    const link = list?.querySelector(`[data-bike-id="${CSS.escape(focusBikeId)}"]`)
    ;(link ?? list)?.focus()
  }, [focusBikeId, hasBikes])

  const zones = bikes ? zonesOf(bikes) : []
  const filters = readFilters(params, zones)
  const hasFilters = Boolean(filters.q.trim() || filters.state || filters.zone)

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
  const listLink = { pathname: '/bikes', search: params.toString() }

  // Bike IDs are upper case (MB-2026-017); a typed /bikes/mb-2026-017 opens the same bike.
  if (bikeId && bikeId !== bikeId.toUpperCase()) {
    return <Navigate replace to={{ pathname: `/bikes/${encodeURIComponent(bikeId.toUpperCase())}`, search: params.toString() }} />
  }

  return (
    <>
      <PageHeader title="Bikes" subtitle={bikes && `${bikes.length} bikes in the fleet`} />

      <div className={bikeId ? 'bikes-page__layout has-detail' : 'bikes-page__layout'}>
        <DataState status={status} hasData={Boolean(bikes)} onRetry={reload}>
          {bikes && (
            <section ref={listRef} tabIndex={-1} aria-label="Bike list" className="card bikes-page__list">
              <BikeFilters filters={filters} zones={zones} onChange={setFilter} />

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

        {/* key: a new bike starts with a fresh panel (no data from the previous one). */}
        {bikeId && (
          <BikeDetail
            key={bikeId}
            bikeId={bikeId}
            user={currentUser}
            summary={bikes?.find((b) => b.bikeId === bikeId)}
            closeTo={listLink}
            onChanged={reload}
          />
        )}
      </div>
    </>
  )
}
