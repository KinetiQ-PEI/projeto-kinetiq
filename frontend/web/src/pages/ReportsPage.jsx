import { Link } from 'react-router-dom'
import PageHeader from '../components/PageHeader.jsx'
import DraftNotice from '../components/DraftNotice.jsx'
import DataState from '../components/DataState.jsx'
import Card from '../components/Card.jsx'
import StatCard from '../components/StatCard.jsx'
import UnavailableAction from '../components/UnavailableAction.jsx'
import UsageHeatmap from '../components/reports/UsageHeatmap.jsx'
import useAsync from '../hooks/useAsync.js'
import { DEMAND_FORECASTING } from '../data/users.js'
import { getReport } from '../services/reportsService.js'
import { listModules } from '../services/usersService.js'
import { percent } from '../utils/format.js'
import ScrollRegion from '../components/ScrollRegion.jsx'
import './ReportsPage.css'

// A tree absorbs about 22 kg of CO₂ per year (same rule of thumb as the mockup).
const KG_CO2_PER_TREE_YEAR = 22
const number = (n) => n.toLocaleString('en-GB')

// What these sections still depend on, shown in the draft notice.
const DRAFT_NOTES = [
  'CO₂ by department needs a department attribute in Keycloak that does not exist yet. It will only show groups with several people, so no one can be identified.',
  'The “Model” column of the anomaly patterns (ML) depends on KIQ-58.',
]

async function loadReports() {
  const [report, modules] = await Promise.all([getReport(), listModules()])
  return { report, forecasting: modules.find((m) => m.key === DEMAND_FORECASTING) }
}

function Co2ByDepartment({ rows, totalKg, period }) {
  const max = Math.max(1, ...rows.map((r) => r.kg))
  return (
    <Card title="CO₂ avoided by department" meta={`${number(totalKg)} kg in total · ${period}`}>
      <ul className="co2-bars">
        {rows.map((r) => (
          <li key={r.department}>
            <span className="co2-bars__label">{r.department}</span>
            <span className="co2-bars__value">
              {r.kg} kg <span className="sr-only">({percent(r.kg, totalKg)}% of the total)</span>
            </span>
            <span className="co2-bars__track" aria-hidden="true">
              <span className="co2-bars__bar" style={{ width: `${(r.kg / max) * 100}%` }} />
            </span>
          </li>
        ))}
      </ul>
      <p className="reports__note">
        Method: trip distance × average car emission factor, minus the electricity each bike used × grid factor.
      </p>
      <UnavailableAction>Export ESG report (PDF)</UnavailableAction>
    </Card>
  )
}

function MlPatterns({ rows, period }) {
  return (
    <Card title="Anomaly patterns across the fleet" meta={`ML module · ${period}`}>
      <ScrollRegion label="Anomaly patterns">
        <table className="data-table reports__patterns">
          <caption className="sr-only">Groups of bikes with the same kind of anomaly, {period}</caption>
          <thead>
            <tr>
              <th scope="col">Pattern</th>
              <th scope="col">Model</th>
              <th scope="col" className="is-number">Bikes</th>
              <th scope="col">Suggested action</th>
            </tr>
          </thead>
          <tbody>
            {rows.map((r) => (
              <tr key={r.pattern}>
                <th scope="row">{r.pattern}</th>
                <td>{r.model}</td>
                <td className="is-number">{r.bikes}</td>
                <td>{r.action}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </ScrollRegion>
    </Card>
  )
}

function Forecasting({ module }) {
  const on = module?.enabled
  return (
    <Card title={on ? 'Demand forecasting' : 'Forecasts are switched off'} meta="Demand forecasting · ML">
      <p className="reports__text">
        {on
          ? 'Forecasts of shortages and surpluses per hub are not part of this draft yet.'
          : 'Turn on the demand forecasting module to see expected shortages and surpluses per hub for the next 4 or 24 hours.'}
      </p>
      <Link to="/users-modules" className="card__link">
        Go to Users &amp; modules
      </Link>
    </Card>
  )
}

// Mockup: reports.html · Requirements: RF13, RF15, RF18 (fleet CO₂ saved), RF19 · UC08–UC10
// DRAFT: one fixed period (the Overview's CO₂ month); period, hub and department filters and exports come later.
export default function ReportsPage() {
  const { status, data, reload } = useAsync(loadReports)
  const report = data?.report

  return (
    <>
      <PageHeader
        eyebrow="Business intelligence"
        title="Reports"
        subtitle={report && `${report.period} · how the fleet is used, what it saves and where problems repeat`}
        actions={<UnavailableAction>Export CSV</UnavailableAction>}
      />
      <DraftNotice notes={DRAFT_NOTES} />

      <DataState status={status} hasData={Boolean(data)} onRetry={reload}>
        {report && (
          <>
            <section aria-label={`Key indicators, ${report.period}`} className="stat-grid">
              <StatCard label="Trips" value={number(report.kpis.trips)} hint={`Started in ${report.period}`} />
              <StatCard
                label="Distance ridden"
                value={`${number(report.kpis.distanceKm)} km`}
                hint={`${(report.kpis.distanceKm / report.kpis.trips).toFixed(1)} km per trip`}
              />
              <StatCard
                label="Fleet CO₂ saved"
                value={`${number(report.kpis.co2SavedKg)} kg`}
                hint={`≈ ${Math.round(report.kpis.co2SavedKg / KG_CO2_PER_TREE_YEAR)} trees for a year`}
              />
              <StatCard label="Avg. utilization" value={`${report.kpis.avgUtilizationPct}%`} hint="Bikes in use ÷ active fleet, daily avg." />
              <StatCard label="Turnaround" value={`${report.kpis.turnaroundMinutes} min`} hint="From return to next trip" />
            </section>

            <div className="reports__row">
              <UsageHeatmap {...report.heatmap} period={report.period} />
              <Co2ByDepartment rows={report.co2ByDepartment} totalKg={report.kpis.co2SavedKg} period={report.period} />
            </div>

            <div className="reports__row">
              <MlPatterns rows={report.mlPatterns} period={report.period} />
              <Forecasting module={data.forecasting} />
            </div>
          </>
        )}
      </DataState>
    </>
  )
}
