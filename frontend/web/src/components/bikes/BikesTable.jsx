import { Link } from 'react-router-dom'
import StateBadge from '../StateBadge.jsx'
import { timeAgo } from '../../utils/format.js'
import { isStale, positionLabel } from '../liveMap/position.js'
import './BikesTable.css'

const LOW_BATTERY_PCT = 20

// List of bikes (v_bike_overview). `selectedId` marks the bike open in the detail panel;
// `linkSearch` keeps the current filters when opening a bike. `data-bike-id` lets the page focus a row's
// link after the detail panel closes. `positionsNow` (Live map only) is the current time and adds a
// "Position" column: "Just now", "Last seen 3 min ago" or "No position". `outsideMap` (a Set of bike IDs) adds
// "Outside the map area" for positions the map cannot draw.
export default function BikesTable({ bikes, selectedId, linkSearch, positionsNow, outsideMap }) {
  const showPosition = positionsNow != null
  return (
    <div className="table-scroll">
      <table className="data-table bikes-table">
        <caption className="sr-only">Bikes, with state, zone, battery and open maintenance tickets</caption>
        <thead>
          <tr>
            <th scope="col">Bike</th>
            <th scope="col">State</th>
            <th scope="col">Zone</th>
            <th scope="col" className="is-number">Battery</th>
            <th scope="col" className="is-number">Open tickets</th>
            <th scope="col">State since</th>
            {showPosition && <th scope="col">Position</th>}
          </tr>
        </thead>
        <tbody>
          {bikes.map((bike) => {
            const selected = bike.bikeId === selectedId
            return (
              <tr key={bike.bikeId} aria-current={selected ? 'true' : undefined}>
                <th scope="row">
                  <Link
                    data-bike-id={bike.bikeId}
                    to={{ pathname: `/bikes/${bike.bikeId}`, search: linkSearch }}
                    className="bike-id"
                    aria-current={selected ? 'page' : undefined}
                  >
                    {bike.bikeId}
                  </Link>
                </th>
                <td>
                  <StateBadge state={bike.state} />
                </td>
                <td>{bike.zoneName ?? '—'}</td>
                <td className="is-number">
                  {bike.batteryLevel == null ? '—' : `${bike.batteryLevel}%`}
                  {bike.batteryLevel != null && bike.batteryLevel < LOW_BATTERY_PCT && (
                    <span className="bikes-table__low">Low</span>
                  )}
                </td>
                <td className="is-number">{bike.openTickets || '—'}</td>
                <td>
                  <time dateTime={bike.stateChangedAt}>{timeAgo(Date.parse(bike.stateChangedAt))}</time>
                </td>
                {showPosition && (
                  <td className={isStale(bike, positionsNow) ? 'bikes-table__stale' : undefined}>
                    {positionLabel(bike, positionsNow)}
                    {outsideMap?.has(bike.bikeId) && <span className="bikes-table__outside">Outside the map area</span>}
                  </td>
                )}
              </tr>
            )
          })}
        </tbody>
      </table>
    </div>
  )
}
