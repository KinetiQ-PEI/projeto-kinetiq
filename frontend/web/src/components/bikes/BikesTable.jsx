import { useEffect, useRef } from 'react'
import { Link } from 'react-router-dom'
import StateBadge from '../StateBadge.jsx'
import { timeAgo } from '../../utils/format.js'
import './BikesTable.css'

const LOW_BATTERY_PCT = 20

// List of bikes (v_bike_overview). `selectedId` marks the bike open in the detail panel;
// `linkSearch` keeps the current filters when opening a bike; `focusBikeId` gets keyboard focus
// (used after closing the detail panel, WCAG 2.4.3).
export default function BikesTable({ bikes, selectedId, linkSearch, focusBikeId }) {
  const ref = useRef(null)

  useEffect(() => {
    if (focusBikeId) ref.current?.querySelector(`[data-bike-id="${CSS.escape(focusBikeId)}"]`)?.focus()
  }, [focusBikeId])

  return (
    <div className="table-scroll" ref={ref}>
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
                    className="bikes-table__id"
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
              </tr>
            )
          })}
        </tbody>
      </table>
    </div>
  )
}
