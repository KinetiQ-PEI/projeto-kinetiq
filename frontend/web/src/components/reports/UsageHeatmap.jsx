import Card from '../Card.jsx'
import { twoDigits } from '../../utils/format.js'
import ScrollRegion from '../ScrollRegion.jsx'
import './UsageHeatmap.css'

const LEVELS = 5

// Trips started per weekday and hour, as a real table: every cell shows its number, the shade only adds
// emphasis (WCAG 1.4.1), and screen readers get row and column headers.
export default function UsageHeatmap({ firstHour, rows, period }) {
  const max = Math.max(1, ...rows.flatMap((r) => r.trips))
  const hours = rows[0]?.trips.map((_, i) => twoDigits(firstHour + i)) ?? []
  const level = (n) => Math.min(LEVELS - 1, Math.floor((n / max) * LEVELS))

  return (
    <Card title="When bikes are used" meta={`Trips started per hour · ${period}`}>
      <ScrollRegion label="Trips per weekday and hour">
        <table className="heatmap">
          <caption className="sr-only">
            Trips started per weekday and hour, {period}, {hours[0]}:00 to {hours.at(-1)}:00
          </caption>
          <thead>
            <tr>
              <td />
              {hours.map((h) => (
                <th key={h} scope="col">
                  {h}
                  <span className="sr-only">:00</span>
                </th>
              ))}
            </tr>
          </thead>
          <tbody>
            {rows.map((r) => (
              <tr key={r.day}>
                <th scope="row">{r.day}</th>
                {r.trips.map((n, i) => (
                  <td key={hours[i]} className={`heatmap__cell heatmap__cell--${level(n)}`}>
                    {n}
                  </td>
                ))}
              </tr>
            ))}
          </tbody>
        </table>
      </ScrollRegion>
      <p className="heatmap__legend" aria-hidden="true">
        Fewer trips
        {Array.from({ length: LEVELS }, (_, i) => (
          <span key={i} className={`heatmap__cell heatmap__cell--${i}`} />
        ))}
        More trips
      </p>
    </Card>
  )
}
