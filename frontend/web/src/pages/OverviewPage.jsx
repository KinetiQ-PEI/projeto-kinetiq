import { useCallback, useEffect, useState } from 'react'
import PageHeader from '../components/PageHeader.jsx'
import LiveIndicator from '../components/LiveIndicator.jsx'
import SelectField from '../components/SelectField.jsx'
import CardState, { LoadError } from '../components/CardState.jsx'
import SampleDataNote from '../components/SampleDataNote.jsx'
import KpiGrid from '../components/overview/KpiGrid.jsx'
import FleetStateCard from '../components/overview/FleetStateCard.jsx'
import OpenAlertsCard from '../components/overview/OpenAlertsCard.jsx'
import ZonesTable from '../components/overview/ZonesTable.jsx'
import HourlyUsageChart from '../components/overview/HourlyUsageChart.jsx'
import useAsync from '../hooks/useAsync.js'
import {
  HOURLY_USAGE_IS_SAMPLE,
  SHIFTS_ARE_SAMPLE,
  getFleetSummary,
  getHourlyUsage,
  getKpis,
  getShifts,
  getZoneStats,
  getZones,
} from '../services/overviewService.js'
import { acknowledgeAlert, createMaintenanceTicket, getOpenAlerts } from '../services/alertsService.js'
import { currentUser } from '../services/session.js'
import './OverviewPage.css'

// Until the WebSocket Service exists (RF04), the page polls every 30 s.
const REFRESH_MS = 30000
const ALL_ZONES = 'all'

// Mockup: index.html · Requirements: RF09, RF10, RF11, RF18, RNF01, RNF02, RNF04, RNF05, RNF08
// Each request has its own state: a card whose request fails shows its own error and Retry, and the rest
// of the page still works (e.g. with an endpoint missing or a service down).
export default function OverviewPage() {
  const summary = useAsync(getFleetSummary)
  const kpis = useAsync(getKpis)
  const alerts = useAsync(getOpenAlerts)
  const zones = useAsync(getZones)
  const zoneStats = useAsync(getZoneStats)
  const hourlyUsage = useAsync(getHourlyUsage)
  const shifts = useAsync(getShifts)
  const [zoneId, setZoneId] = useState(ALL_ZONES)
  const [shift, setShift] = useState('')

  const { refresh: refreshSummary } = summary
  const { refresh: refreshKpis } = kpis
  const { refresh: refreshAlerts } = alerts
  const { refresh: refreshZones } = zones
  const { refresh: refreshZoneStats } = zoneStats

  // Sample data (hourly usage, shifts) is not polled: it never changes.
  useEffect(() => {
    const id = setInterval(() => {
      refreshSummary()
      refreshKpis()
      refreshAlerts()
      refreshZones()
      refreshZoneStats()
    }, REFRESH_MS)
    return () => clearInterval(id)
  }, [refreshSummary, refreshKpis, refreshAlerts, refreshZones, refreshZoneStats])

  const handleAcknowledge = useCallback(
    async (alert) => {
      await acknowledgeAlert(alert.alertId)
      refreshAlerts()
    },
    [refreshAlerts],
  )

  // A ticket can take the bike out of service, so the counts change too.
  const handleCreateTicket = useCallback(
    async (alert) => {
      const ticket = await createMaintenanceTicket({ alertId: alert.alertId, bikeId: alert.bikeId, reason: alert.details })
      refreshAlerts()
      refreshSummary()
      refreshZoneStats()
      return ticket
    },
    [refreshAlerts, refreshSummary, refreshZoneStats],
  )

  const inZone = (item) => zoneId === ALL_ZONES || item.zoneId === zoneId

  // "Updated X ago" is the oldest of the live data on screen, so it turns amber when any card is stale.
  const loadedTimes = [summary, kpis, alerts, zones, zoneStats].map((r) => r.updatedAt).filter(Boolean)
  const updatedAt = loadedTimes.length > 0 ? Math.min(...loadedTimes) : null

  // Only hubs: the operating area and restricted zones are not filters.
  const hubs = (zones.data ?? []).filter((z) => z.kind === 'HUB')

  return (
    <>
      <PageHeader
        title="Fleet overview"
        subtitle={
          summary.data &&
          `${summary.data.name} · ${summary.data.registeredBikes} ${summary.data.registeredBikes === 1 ? 'bike' : 'bikes'} registered`
        }
        actions={
          <>
            <LiveIndicator updatedAt={updatedAt} />
            {zones.data == null && zones.status === 'error' ? (
              <LoadError what="the zones" error={zones.error} onRetry={zones.reload} />
            ) : (
              <SelectField
                label="Zone"
                value={zoneId}
                onChange={setZoneId}
                minWidth={160}
                disabled={zones.data == null}
                options={[
                  { value: ALL_ZONES, label: 'All zones' },
                  ...hubs.map((z) => ({ value: z.zoneId, label: z.name })),
                ]}
              />
            )}
            {/* TODO: the shift filter has no data behind it yet (needs trips per shift from the API). */}
            {shifts.data && (
              <SelectField
                label={SHIFTS_ARE_SAMPLE ? 'Shift (sample data)' : 'Shift'}
                value={shift || shifts.data[0]}
                onChange={setShift}
                options={shifts.data.map((s) => ({ value: s, label: s }))}
              />
            )}
          </>
        }
      />

      {/* KPIs and fleet state are fleet-wide: the API has no per-zone breakdown yet. */}
      <KpiGrid summary={summary} kpis={kpis} />

      <div className="overview__row">
        <div className="overview__column">
          <CardState resource={summary} title="Fleet by state" what="the fleet state">
            {(fleet, notice) => <FleetStateCard byStatus={fleet.byStatus} notice={notice} />}
          </CardState>
          <CardState resource={hourlyUsage} title="Bikes in use per hour" what="the hourly usage">
            {(usage, notice) => (
              <HourlyUsageChart
                {...usage}
                notice={
                  <>
                    {notice}
                    {HOURLY_USAGE_IS_SAMPLE && (
                      <SampleDataNote>Hourly usage is not available from the API yet.</SampleDataNote>
                    )}
                  </>
                }
              />
            )}
          </CardState>
        </div>
        <CardState resource={alerts} title="Open alerts" what="the open alerts">
          {(openAlerts, notice) => (
            <OpenAlertsCard
              alerts={openAlerts.filter(inZone)}
              // Without the zones, alerts show the zone code instead of its name.
              zones={zones.data ?? []}
              user={currentUser}
              notice={notice}
              onAcknowledge={handleAcknowledge}
              onCreateTicket={handleCreateTicket}
            />
          )}
        </CardState>
      </div>

      <CardState resource={zoneStats} title="Zones" what="the bikes per zone">
        {(stats, notice) => <ZonesTable zones={zones.data ?? []} zoneStats={stats.filter(inZone)} notice={notice} />}
      </CardState>
    </>
  )
}
