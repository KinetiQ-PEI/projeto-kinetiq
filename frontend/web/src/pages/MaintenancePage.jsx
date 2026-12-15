import { useEffect, useRef, useState } from 'react'
import PageHeader from '../components/PageHeader.jsx'
import DataState from '../components/DataState.jsx'
import StatCard from '../components/StatCard.jsx'
import SegmentedControl from '../components/SegmentedControl.jsx'
import TicketCard from '../components/maintenance/TicketCard.jsx'
import TicketActions from '../components/maintenance/TicketActions.jsx'
import useAsync from '../hooks/useAsync.js'
import { SEVERITY_ORDER } from '../data/alerts.js'
import { TICKET_SOURCES, TICKET_STATUS, TICKET_STATUS_ORDER } from '../data/maintenance.js'
import { can } from '../data/permissions.js'
import { listTickets } from '../services/maintenanceService.js'
import { currentUser } from '../services/session.js'
import './MaintenancePage.css'

const ALL = 'all'
const SOURCE_OPTIONS = [
  { value: ALL, label: 'All sources' },
  ...Object.entries(TICKET_SOURCES).map(([value, label]) => ({ value, label })),
]

// By column first (only resolved tickets have resolvedAt). Unresolved: most serious first, then newest.
// Resolved: most recently resolved first.
function byPriority(a, b) {
  const column = TICKET_STATUS_ORDER.indexOf(a.status) - TICKET_STATUS_ORDER.indexOf(b.status)
  if (column) return column
  if (a.status === 'RESOLVED') return b.resolvedAt.localeCompare(a.resolvedAt)
  const severity = SEVERITY_ORDER.indexOf(a.severity) - SEVERITY_ORDER.indexOf(b.severity)
  return severity || b.openedAt.localeCompare(a.openedAt)
}

// Mockup: maintenance.html · Requirements: RF07, RF08, RF11 · UC05–UC07 (technician's ticket queue)
// Technicians claim OPEN tickets and resolve the ones they claimed; other roles see the board read-only.
export default function MaintenancePage() {
  const user = currentUser
  const { status, data: tickets, reload } = useAsync(listTickets)
  const [source, setSource] = useState(ALL)
  const [feedback, setFeedback] = useState(null) // { tone: 'success' | 'error', text }
  const focusTicketId = useRef(null)
  const readOnly = !can(user, 'tickets:claim') && !can(user, 'tickets:resolve')

  // WCAG 2.4.3: after a claim or resolve the ticket moves to another column and its button is gone, so once
  // the list has reloaded, focus goes to the ticket's title (or to the board if it is no longer shown).
  useEffect(() => {
    const ticketId = focusTicketId.current
    if (!ticketId || status !== 'success') return
    focusTicketId.current = null
    const title = document.querySelector(`[data-ticket-id="${CSS.escape(ticketId)}"]`)
    ;(title ?? document.getElementById('tickets-board'))?.focus()
  }, [status, tickets])

  // Success or failure, the list is reloaded: a 409 means someone else changed the ticket or the bike.
  function handleDone(ticketId, result) {
    setFeedback(result)
    focusTicketId.current = ticketId
    reload()
  }

  const all = tickets ?? []
  const visible = all.filter((t) => source === ALL || t.source === source).sort(byPriority)
  const count = (s) => all.filter((t) => t.status === s).length
  const openTickets = all.filter((t) => t.status === 'OPEN')
  const bikesOut = new Set(all.filter((t) => t.status !== 'RESOLVED').map((t) => t.bikeId)).size

  return (
    <>
      <PageHeader
        eyebrow="Predictive maintenance"
        title="Maintenance"
        subtitle="Tickets opened by alert rules, the ML anomaly module, riders and operators"
      />

      <DataState status={status} hasData={Boolean(tickets)} onRetry={reload}>
        {tickets && (
          <>
            <section aria-label="Key indicators" className="stat-grid">
              <StatCard
                label="Open tickets"
                value={openTickets.length}
                hint={`${openTickets.filter((t) => t.severity === 'CRITICAL').length} critical`}
              />
              <StatCard label="Being repaired" value={count('CLAIMED')} hint="Claimed by technicians" />
              <StatCard label="Bikes with open tickets" value={bikesOut} hint="Open or claimed" />
              <StatCard label="Resolved" value={count('RESOLVED')} hint="All time" />
            </section>

            <div className="maintenance__toolbar">
              <SegmentedControl label="Filter tickets by source" value={source} options={SOURCE_OPTIONS} onChange={setSource} />
              <p className="maintenance__count" role="status">
                Showing {visible.length} of {all.length} tickets
              </p>
            </div>

            {readOnly && (
              <p className="maintenance__note" role="note">
                Only maintenance technicians can claim and resolve tickets.
              </p>
            )}
            <p role="status" className={feedback ? `maintenance__feedback is-${feedback.tone}` : 'sr-only'}>
              {feedback?.text}
            </p>

            <div id="tickets-board" className="maintenance__board" tabIndex={-1} aria-label="Ticket board">
              {TICKET_STATUS_ORDER.map((s) => {
                const column = visible.filter((t) => t.status === s)
                return (
                  <section key={s} className="maintenance__column" aria-labelledby={`tickets-${s}`}>
                    <h2 id={`tickets-${s}`} className="maintenance__column-title">
                      <span className={`maintenance__dot maintenance__dot--${s.toLowerCase()}`} aria-hidden="true" />
                      {TICKET_STATUS[s]}
                      <span className="maintenance__column-count">
                        {column.length}
                        <span className="sr-only"> tickets</span>
                      </span>
                    </h2>
                    {column.length > 0 ? (
                      <ul className="maintenance__list">
                        {column.map((t) => (
                          <li key={t.ticketId}>
                            <TicketCard
                              ticket={t}
                              user={user}
                              actions={<TicketActions ticket={t} user={user} onDone={(result) => handleDone(t.ticketId, result)} />}
                            />
                          </li>
                        ))}
                      </ul>
                    ) : (
                      <p className="table-empty">No tickets.</p>
                    )}
                  </section>
                )
              })}
            </div>
          </>
        )}
      </DataState>
    </>
  )
}
