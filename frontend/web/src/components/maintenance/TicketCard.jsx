import { useId } from 'react'
import { Link } from 'react-router-dom'
import SeverityBadge from '../SeverityBadge.jsx'
import { TICKET_RESOLUTIONS, TICKET_SOURCES } from '../../data/maintenance.js'
import { formatDateTime, timeAgo } from '../../utils/format.js'

const ago = (iso) => <time dateTime={iso}>{timeAgo(Date.parse(iso))}</time>

// Who has the ticket: assignedTo is the technician's Keycloak id (sub). The API does not send the name yet
// (assignedToName is null), so it reads "a technician" unless it is the signed-in user.
function assigneeName({ assignedTo, assignedToName }, user) {
  if (assignedTo && assignedTo === user?.id) return 'you'
  return assignedToName ?? 'a technician'
}

// One ticket on the maintenance board. `actions` (Claim / Resolve) go at the bottom. The title can take focus
// (data-ticket-id), so the page can move focus to the ticket after it changes column (WCAG 2.4.3).
export default function TicketCard({ ticket, user, actions = null }) {
  const titleId = useId()
  const { code, bikeId, source, severity, title, details, status, resolution, resolutionNotes } = ticket
  const assignee = assigneeName(ticket, user)

  return (
    <article className="card ticket-card" aria-labelledby={titleId}>
      <div className="ticket-card__top">
        <SeverityBadge severity={severity} />
        <span className="ticket-card__code">{code}</span>
      </div>

      <h3 id={titleId} className="ticket-card__title" tabIndex={-1} data-ticket-id={ticket.ticketId}>
        <span className="sr-only">{code}: </span>
        {title}
      </h3>

      <p className="ticket-card__meta">
        <Link to={`/bikes/${bikeId}`} className="bike-id">
          {bikeId}
        </Link>{' '}
        · opened {ago(ticket.openedAt)}
      </p>

      <span className="ticket-card__source">{TICKET_SOURCES[source] ?? source}</span>

      {details && <p className="ticket-card__details">{details}</p>}

      {status === 'CLAIMED' && (
        <p className="ticket-card__meta">
          Claimed by <strong>{assignee}</strong> · {ago(ticket.claimedAt)}
        </p>
      )}
      {status === 'RESOLVED' && (
        <p className="ticket-card__meta">
          {TICKET_RESOLUTIONS[resolution] ?? resolution} by <strong>{assignee}</strong> ·{' '}
          <time dateTime={ticket.resolvedAt}>{formatDateTime(ticket.resolvedAt)}</time>
        </p>
      )}
      {status === 'RESOLVED' && resolutionNotes && (
        <p className="ticket-card__details">
          <span className="ticket-card__notes-label">Notes:</span> {resolutionNotes}
        </p>
      )}

      {actions}
    </article>
  )
}
