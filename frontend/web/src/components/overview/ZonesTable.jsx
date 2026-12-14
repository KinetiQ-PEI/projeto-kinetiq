import { Link } from 'react-router-dom'
import Card from '../Card.jsx'
import ScrollRegion from '../ScrollRegion.jsx'
import { percent } from '../../utils/format.js'
import './ZonesTable.css'

// Bikes per zone and state (RF26). Availability = available ÷ (available + in use + in maintenance).
export default function ZonesTable({ zones, zoneStats, notice }) {
  const zoneName = Object.fromEntries(zones.map((z) => [z.zoneId, z.name]))

  return (
    <Card
      title="Zones"
      notice={notice}
      action={
        <Link to="/live-map" className="card__link">
          Open live map
        </Link>
      }
    >
      <ScrollRegion label="Zones table">
        <table className="data-table zones-table">
          <caption className="sr-only">Bikes per zone and state</caption>
          <thead>
            <tr>
              <th scope="col">Zone</th>
              <th scope="col" className="is-number">
                Available
              </th>
              <th scope="col" className="is-number">
                In use
              </th>
              <th scope="col" className="is-number">
                In maintenance
              </th>
              <th scope="col" className="zones-table__availability">
                Availability
              </th>
            </tr>
          </thead>
          <tbody>
            {zoneStats.map((row) => {
              const bikes = row.AVAILABLE + row.IN_USE + row.IN_MAINTENANCE
              // A zone without bikes has no availability: "—" and an empty bar, not 0%.
              const availability = bikes > 0 ? percent(row.AVAILABLE, bikes) : null
              return (
                <tr key={row.zoneId}>
                  <th scope="row">{zoneName[row.zoneId] ?? row.zoneId}</th>
                  <td className="is-number">{row.AVAILABLE}</td>
                  <td className="is-number">{row.IN_USE}</td>
                  <td className="is-number">{row.IN_MAINTENANCE}</td>
                  <td>
                    <div className="zones-table__meter">
                      <div className="zones-table__track" aria-hidden="true">
                        <div className="zones-table__fill" style={{ width: `${availability ?? 0}%` }} />
                      </div>
                      <span className="zones-table__value">
                        {availability == null ? (
                          <>
                            <span aria-hidden="true">—</span>
                            <span className="sr-only">No bikes</span>
                          </>
                        ) : (
                          `${availability}%`
                        )}
                      </span>
                    </div>
                  </td>
                </tr>
              )
            })}
          </tbody>
        </table>
      </ScrollRegion>
      {zoneStats.length === 0 && <p className="table-empty">No zones match the filter.</p>}
    </Card>
  )
}
