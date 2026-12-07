import { useId, useState } from 'react'
import ConfirmDialog from '../ConfirmDialog.jsx'
import { claimTicket, NOTES_MAX, resolveTicket } from '../../services/maintenanceService.js'
import { getBikeState } from '../../services/bikesService.js'
import { can } from '../../data/permissions.js'
import { TICKET_RESOLUTIONS } from '../../data/maintenance.js'
import { describeTicketError } from '../../utils/errors.js'

// What each outcome does to the bike, shown in the dialog (RNF05) and next to the radio buttons.
const OUTCOMES = {
  REPAIRED: 'The bike goes back to the fleet (Available), unless it has other unresolved tickets.',
  RETIRED: 'The bike leaves the fleet for good (Retired). This cannot be undone.',
}

// After resolving, say where the bike ended up: a repair only returns it to the fleet when it has no other
// unresolved ticket (attention point 2), so the text follows the bike's state, not the chosen outcome.
async function resolvedText(ticket, resolution, role) {
  const done = `${ticket.code} resolved as ${TICKET_RESOLUTIONS[resolution]}.`
  try {
    const { state } = await getBikeState(ticket.bikeId, role)
    if (state === 'RETIRED') return `${done} ${ticket.bikeId} has left the fleet.`
    if (state === 'AVAILABLE') return `${done} ${ticket.bikeId} is back in the fleet (Available).`
    if (state === 'IN_MAINTENANCE') return `${done} ${ticket.bikeId} stays in maintenance: it has other unresolved tickets.`
    if (state === 'IN_USE') return `${done} ${ticket.bikeId} is still on a trip.`
  } catch {
    // The ticket is resolved; only the bike's state could not be read.
  }
  return done
}

// Claim (OPEN tickets) and Resolve (CLAIMED tickets of the current technician), each with a confirmation.
// `onDone({ tone, text })` runs after a success or a failure, so the page can reload, announce and move focus.
export default function TicketActions({ ticket, user, onDone }) {
  const [mode, setMode] = useState(null) // 'claim' | 'resolve' | null
  const [resolution, setResolution] = useState('REPAIRED')
  const [notes, setNotes] = useState('')
  const [busy, setBusy] = useState(false)
  const outcomeName = useId()
  const notesId = useId()
  const notesHintId = useId()

  const canClaim = ticket.status === 'OPEN' && can(user, 'tickets:claim')
  const canResolve = ticket.status === 'CLAIMED' && ticket.assignedTo === user.id && can(user, 'tickets:resolve')
  if (!canClaim && !canResolve) return null

  function open(next) {
    setMode(next)
    setResolution('REPAIRED')
    setNotes('')
  }

  async function confirm() {
    setBusy(true)
    try {
      if (mode === 'claim') {
        await claimTicket(ticket.ticketId)
        onDone({ tone: 'success', text: `${ticket.code} claimed. It is now in the Claimed column, assigned to you.` })
      } else {
        await resolveTicket(ticket.ticketId, { resolution, notes: notes.trim() || null })
        onDone({ tone: 'success', text: await resolvedText(ticket, resolution, user.role) })
      }
    } catch (error) {
      const action = mode === 'claim' ? 'claim' : resolution === 'RETIRED' ? 'retire' : 'repair'
      onDone({ tone: 'error', text: describeTicketError(error, ticket.code, action) })
    } finally {
      setBusy(false)
      setMode(null)
    }
  }

  const retiring = mode === 'resolve' && resolution === 'RETIRED'

  return (
    <div className="ticket-card__actions">
      {canClaim && (
        <button type="button" className="button button--primary" onClick={() => open('claim')}>
          Claim<span className="sr-only"> {ticket.code}</span>
        </button>
      )}
      {canResolve && (
        <button type="button" className="button button--primary" onClick={() => open('resolve')}>
          Resolve<span className="sr-only"> {ticket.code}</span>
        </button>
      )}

      <ConfirmDialog
        open={Boolean(mode)}
        title={mode === 'claim' ? `Claim ${ticket.code} for ${ticket.bikeId}?` : `Resolve ${ticket.code} for ${ticket.bikeId}?`}
        confirmLabel={mode === 'claim' ? 'Claim' : retiring ? 'Resolve and retire' : 'Resolve as Repaired'}
        tone={retiring ? 'danger' : 'primary'}
        busy={busy}
        onConfirm={confirm}
        onCancel={() => setMode(null)}
      >
        {mode === 'claim' && (
          <p>The ticket is assigned to you and moves to Claimed. Only you can resolve it.</p>
        )}
        {mode === 'resolve' && (
          <>
            <fieldset className="ticket-resolve__outcome">
              <legend className="field__label">Outcome</legend>
              {Object.entries(OUTCOMES).map(([value, text]) => (
                <label key={value} className="ticket-resolve__option">
                  <input
                    type="radio"
                    name={outcomeName}
                    value={value}
                    checked={resolution === value}
                    onChange={() => setResolution(value)}
                  />
                  <span>
                    <strong>{TICKET_RESOLUTIONS[value]}</strong>
                    <span className="ticket-resolve__hint">{text}</span>
                  </span>
                </label>
              ))}
            </fieldset>
            <div className="field">
              <label htmlFor={notesId} className="field__label">
                Notes (optional)
              </label>
              <textarea
                id={notesId}
                className="field__control ticket-resolve__notes"
                rows={3}
                maxLength={NOTES_MAX}
                aria-describedby={notesHintId}
                value={notes}
                onChange={(e) => setNotes(e.target.value)}
              />
              <span id={notesHintId} className="field__hint">
                What was done or found. Up to {NOTES_MAX} characters.
              </span>
            </div>
          </>
        )}
      </ConfirmDialog>
    </div>
  )
}
