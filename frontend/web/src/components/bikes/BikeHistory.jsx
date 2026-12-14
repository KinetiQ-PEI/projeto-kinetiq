import { ACTOR_ROLES, eventLabel } from '../../data/lifecycle.js'
import { BIKE_STATUS } from '../../data/bikeStatus.js'
import { formatDateTime } from '../../utils/format.js'

const label = (state) => BIKE_STATUS[state]?.label ?? state

// actorId the Fleet Management service records when it sends a bike to maintenance itself at the end of a
// trip, because of an open ticket (BikeLifecycleService.MAINTENANCE_ACTOR).
const MAINTENANCE_TICKET_ACTOR = 'maintenance-ticket'

// Who made the change. actorId is the Keycloak id (sub), which means nothing to a person, so it is never shown:
// "you" when it is the signed-in user, otherwise only the role.
function actorName({ actorRole, actorId }, user) {
  if (actorId && actorId === user?.id) return 'you'
  const role = ACTOR_ROLES[actorRole] ?? actorRole
  if (actorRole === 'SYSTEM' && actorId === MAINTENANCE_TICKET_ACTOR) return `${role} (maintenance ticket)`
  return role
}

// State history of one bike (RF07), most recent first: when, what changed, who and why.
export default function BikeHistory({ items, user }) {
  if (items.length === 0) return <p className="table-empty">No state changes recorded yet.</p>

  return (
    <ol className="bike-history">
      {items.map((item) => (
        <li key={`${item.occurredAt}-${item.event}`} className="bike-history__item">
          <time dateTime={item.occurredAt} className="bike-history__when">
            {formatDateTime(item.occurredAt)}
          </time>
          <span className="bike-history__what">
            {eventLabel(item.event)}: {label(item.fromState)}{' '}
            <span aria-hidden="true">→</span>
            <span className="sr-only">to</span> {label(item.toState)}
          </span>
          <span className="bike-history__who">
            by {actorName(item, user)}
            {item.reason && ` · ${item.reason}`}
          </span>
        </li>
      ))}
    </ol>
  )
}
