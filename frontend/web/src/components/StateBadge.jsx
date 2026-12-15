import { BIKE_STATUS } from '../data/bikeStatus.js'
import './StateBadge.css'

// Bike state as a coloured dot + text (the text carries the meaning, WCAG 1.4.1).
export default function StateBadge({ state }) {
  const status = BIKE_STATUS[state]
  return (
    <span className="state-badge">
      <span className="state-badge__dot" style={{ background: status?.color }} aria-hidden="true" />
      {status?.label ?? state}
    </span>
  )
}
