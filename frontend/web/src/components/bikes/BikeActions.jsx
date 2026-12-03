import { useId, useState } from 'react'
import ConfirmDialog from '../ConfirmDialog.jsx'
import { requestTransition } from '../../services/bikesService.js'
import { createMaintenanceTicket } from '../../services/maintenanceService.js'
import { eventLabel } from '../../data/lifecycle.js'
import { describeActionError } from '../../utils/errors.js'

// What each event does, shown in the confirmation (RNF05: actions with operational impact ask first).
const CONSEQUENCES = {
  START_TRIP: 'The bike will be marked as in use.',
  END_TRIP: 'The trip ends and the bike becomes available again.',
  SEND_TO_MAINTENANCE: 'A maintenance ticket is created and the bike is taken out of service right away (In maintenance).',
  COMPLETE_REPAIR: 'The bike goes back to the fleet as Available.',
  RETIRE: 'The bike leaves the active fleet and the live map. Its history is kept. This cannot be undone.',
}

const REASON_MAX = 500 // same limit as the API

// Buttons for the events the API allows for this role (allowedEvents), each with a confirmation.
// Retiring also asks to type the bike ID, as in the mockup. `onDone(message)` runs after a success.
export default function BikeActions({ bike, user, onDone, onError }) {
  const [event, setEvent] = useState(null)
  const [reason, setReason] = useState('')
  const [typedId, setTypedId] = useState('')
  const [busy, setBusy] = useState(false)
  const reasonId = useId()
  const reasonHintId = useId()
  const typedIdId = useId()

  if (bike.allowedEvents.length === 0) return null

  function open(next) {
    setEvent(next)
    setReason('')
    setTypedId('')
  }

  async function confirm() {
    const label = eventLabel(event)
    const note = reason.trim() || null
    setBusy(true)
    try {
      // Maintenance goes through a ticket, so it reaches the technician's queue (the API does the transition).
      if (event === 'SEND_TO_MAINTENANCE') {
        await createMaintenanceTicket({ bikeId: bike.bikeId, reason: note })
        onDone(`Maintenance ticket created for ${bike.bikeId}. The bike is now in maintenance.`)
      } else {
        await requestTransition(bike.bikeId, { event, actorRole: user.role, actorId: user.id, reason: note })
        onDone(`${label}: done for ${bike.bikeId}.`)
      }
    } catch (error) {
      onError(describeActionError(error, bike.bikeId, label.toLowerCase()))
    } finally {
      setBusy(false)
      setEvent(null)
    }
  }

  const retiring = event === 'RETIRE'

  return (
    <div>
      <h3 className="bike-detail__subtitle">Actions</h3>
      <div className="bike-actions">
        {bike.allowedEvents.map((e) => (
          <button
            key={e}
            type="button"
            className={e === 'RETIRE' ? 'button button--danger' : 'button'}
            onClick={() => open(e)}
          >
            {eventLabel(e)}
          </button>
        ))}
      </div>

      <ConfirmDialog
        open={Boolean(event)}
        title={event ? `${eventLabel(event)} ${bike.bikeId}?` : ''}
        confirmLabel={event ? eventLabel(event) : 'Confirm'}
        tone={retiring ? 'danger' : 'primary'}
        busy={busy}
        confirmDisabled={retiring && typedId.trim().toUpperCase() !== bike.bikeId}
        onConfirm={confirm}
        onCancel={() => setEvent(null)}
      >
        <p>{CONSEQUENCES[event]}</p>
        <div className="field">
          <label htmlFor={reasonId} className="field__label">
            Reason (optional)
          </label>
          <textarea
            id={reasonId}
            className="field__control bike-actions__reason"
            rows={2}
            maxLength={REASON_MAX}
            aria-describedby={reasonHintId}
            value={reason}
            onChange={(e) => setReason(e.target.value)}
          />
          <span id={reasonHintId} className="field__hint">
            Up to {REASON_MAX} characters.
          </span>
        </div>
        {retiring && (
          <div className="field bike-actions__confirm-id">
            <label htmlFor={typedIdId} className="field__label">
              Type {bike.bikeId} to confirm
            </label>
            <input
              id={typedIdId}
              className="field__control"
              autoComplete="off"
              value={typedId}
              onChange={(e) => setTypedId(e.target.value)}
            />
          </div>
        )}
      </ConfirmDialog>
    </div>
  )
}
