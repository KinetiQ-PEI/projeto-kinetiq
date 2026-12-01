import { ACTOR_ROLES, LIFECYCLE_EVENTS } from '../../data/lifecycle.js'
import { BIKE_STATUS } from '../../data/bikeStatus.js'
import { formatDateTime } from '../../utils/format.js'

const label = (state) => BIKE_STATUS[state]?.label ?? state

// State history of one bike (RF07), most recent first: when, what changed, who and why.
export default function BikeHistory({ items }) {
  if (items.length === 0) return <p className="table-empty">No state changes recorded yet.</p>

  return (
    <ol className="bike-history">
      {items.map((item) => (
        <li key={`${item.occurredAt}-${item.event}`} className="bike-history__item">
          <time dateTime={item.occurredAt} className="bike-history__when">
            {formatDateTime(item.occurredAt)}
          </time>
          <span className="bike-history__what">
            {LIFECYCLE_EVENTS[item.event] ?? item.event}: {label(item.fromState)}{' '}
            <span aria-hidden="true">→</span>
            <span className="sr-only">to</span> {label(item.toState)}
          </span>
          <span className="bike-history__who">
            by {ACTOR_ROLES[item.actorRole] ?? item.actorRole}
            {item.actorId && ` (${item.actorId})`}
            {item.reason && ` · ${item.reason}`}
          </span>
        </li>
      ))}
    </ol>
  )
}
