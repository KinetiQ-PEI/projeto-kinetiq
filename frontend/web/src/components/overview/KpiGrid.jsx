import StatCard from '../StatCard.jsx'
import { LoadError } from '../CardState.jsx'
import { percent } from '../../utils/format.js'

// No value: a dash on screen, words for screen readers.
const noValue = (text) => (
  <>
    <span aria-hidden="true">—</span>
    <span className="sr-only">{text}</span>
  </>
)

// One tile that needs `resource` (from useAsync): loading, error with Retry, or `children(data, notice)`,
// where `notice` is the "could not refresh" message (or null) for the tile to show.
function KpiTile({ label, resource, what, children }) {
  const { status, data, error, reload } = resource
  if (data != null) {
    return children(data, status === 'error' ? <LoadError what={what} error={error} onRetry={reload} refresh /> : null)
  }
  return (
    <StatCard
      label={label}
      value={noValue(status === 'error' ? 'Not loaded' : 'Loading')}
      notice={
        status === 'error' ? (
          <LoadError what={what} error={error} onRetry={reload} />
        ) : (
          <span role="status" className="stat-card__hint stat-card__hint--muted">
            Loading…
          </span>
        )
      }
    />
  )
}

// The three live KPI tiles at the top of the Overview (RF09). Each tile loads and fails on its own:
// `summary` (GET /fleet/summary) and `kpis` (GET /fleet/kpis) are useAsync resources.
// Availability and utilization are computed over the active fleet (everything except RETIRED).
// CO₂ is a monthly figure and lives on the Reports page (RF13, RF18).
export default function KpiGrid({ summary, kpis }) {
  const byStatus = summary.data?.byStatus
  const activeFleet = byStatus ? byStatus.AVAILABLE + byStatus.IN_USE + byStatus.IN_MAINTENANCE : 0

  return (
    <section aria-label="Key indicators" className="stat-grid">
      <KpiTile label="Availability" resource={summary} what="the availability">
        {({ byStatus: { AVAILABLE } }, notice) =>
          // No active bikes: there is no availability to show, not 0%.
          activeFleet === 0 ? (
            <StatCard label="Availability" value={noValue('Not available')} hint="No active bikes" notice={notice} />
          ) : (
            <StatCard
              label="Availability"
              value={`${percent(AVAILABLE, activeFleet)}%`}
              hint={`${AVAILABLE} of ${activeFleet} active bikes`}
              notice={notice}
            />
          )
        }
      </KpiTile>

      <KpiTile label="Active trips" resource={kpis} what="the active trips">
        {({ activeTrips, activeTripsDeltaVsYesterday: delta }, notice) => {
          const up = delta > 0
          return (
            <StatCard
              label="Active trips"
              value={activeTrips}
              hint={
                <>
                  {/* Utilization needs the summary: left out while it is not loaded. */}
                  {byStatus && `${percent(byStatus.IN_USE, activeFleet)}% utilization · `}
                  {/* No change: no arrow, and the hint's neutral colour. */}
                  {delta === 0 ? (
                    'Same as yesterday'
                  ) : (
                    <span className={up ? 'stat-card__delta--up' : 'stat-card__delta--down'}>
                      <span aria-hidden="true">{up ? '▲' : '▼'}</span>
                      <span className="sr-only">{up ? 'Up' : 'Down'}</span> {Math.abs(delta)} vs. yesterday
                    </span>
                  )}
                </>
              }
              notice={notice}
            />
          )
        }}
      </KpiTile>

      <KpiTile label="Avg. trip duration" resource={kpis} what="the trip duration">
        {({ avgTripMinutes }, notice) => (
          <StatCard
            label="Avg. trip duration"
            // null: no trip ended in the last 7 days.
            value={avgTripMinutes == null ? noValue('No trips ended') : `${avgTripMinutes} min`}
            hint="Last 7 days"
            notice={notice}
          />
        )}
      </KpiTile>
    </section>
  )
}
