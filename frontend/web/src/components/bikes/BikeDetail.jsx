import { useCallback, useEffect, useRef, useState } from 'react'
import { Link } from 'react-router-dom'
import StateBadge from '../StateBadge.jsx'
import BikeHistory from './BikeHistory.jsx'
import BikeActions from './BikeActions.jsx'
import useAsync from '../../hooks/useAsync.js'
import { getBikeState, getBikeTransitions } from '../../services/bikesService.js'
import { BIKE_STATUS, BIKE_STATUS_ORDER } from '../../data/bikeStatus.js'
import { eventLabel } from '../../data/lifecycle.js'
import { timeAgo } from '../../utils/format.js'
import { currentUser } from '../../services/session.js'
import './BikeDetail.css'

// Repairs are completed through the maintenance ticket (Maintenance page), so the bike only goes back to the
// fleet when none of its tickets is still open. COMPLETE_REPAIR is left out of the buttons and of the text
// here; the history still shows it (data/lifecycle.js).
const REPAIR_EVENT = 'COMPLETE_REPAIR'

function NextStep({ state, allowedEvents, repairOnTicket }) {
  let text
  if (state === 'RETIRED') text = 'Retired is final: no further changes are possible.'
  else if (allowedEvents.length > 0) text = `Allowed next: ${allowedEvents.map(eventLabel).join(', ')}.`
  else if (!repairOnTicket) text = 'Your role cannot change the state of this bike.'
  return (
    <p className="bike-detail__next">
      {text}
      {repairOnTicket && (
        <>
          {text && ' '}Repairs are completed from the ticket, on the <Link to="/maintenance">Maintenance page</Link>.
        </>
      )}
    </p>
  )
}

// Detail panel of one bike (RF06, RF07): current state, what can happen next for this role, history
// and the allowed actions. `summary` is the bike's row from the list (battery, zone, tickets);
// `closeTo` goes back to the list; `onChanged` lets the page refresh the list after a change.
export default function BikeDetail({ bikeId, summary, closeTo, onChanged }) {
  const load = useCallback(
    () => Promise.all([getBikeState(bikeId), getBikeTransitions(bikeId)]),
    [bikeId],
  )
  const { status, data, error, reload } = useAsync(load)
  const [loadedBike, history] = data ?? []
  // The API offers COMPLETE_REPAIR to a technician on a bike in maintenance: point to the ticket instead.
  const repairOnTicket = Boolean(loadedBike?.allowedEvents.includes(REPAIR_EVENT))
  const bike = loadedBike && { ...loadedBike, allowedEvents: loadedBike.allowedEvents.filter((e) => e !== REPAIR_EVENT) }
  const [feedback, setFeedback] = useState(null) // { tone: 'success' | 'error', text }
  const [focusRequest, setFocusRequest] = useState(null)
  const titleRef = useRef(null)

  // WCAG 2.4.3: opening a bike moves focus to the panel title (the page gives each bike its own panel, key).
  useEffect(() => {
    titleRef.current?.focus({ preventScroll: true })
  }, [])

  // On narrow screens the panel sits below the list. Once its content is in (the page is tall enough), bring
  // the title to the top, below the sticky header (scroll-padding-top). Focus alone would only scroll until
  // the title peeks in at the bottom of the screen.
  const settled = Boolean(data) || status === 'error'
  useEffect(() => {
    const title = titleRef.current
    if (!settled || !title) return
    const { top, bottom } = title.getBoundingClientRect()
    if (top < 0 || bottom > window.innerHeight) title.scrollIntoView({ block: 'start' })
  }, [settled])

  // WCAG 2.4.3: after an action its button may disappear (new state), so focus goes to the panel title.
  // Runs after ConfirmDialog has closed and returned focus to the button.
  useEffect(() => {
    if (focusRequest) titleRef.current?.focus()
  }, [focusRequest])

  function finish(tone, text) {
    setFeedback({ tone, text })
    setFocusRequest({})
    reload()
    onChanged()
  }

  return (
    <section aria-labelledby="bike-detail-title" className="card bike-detail">
      <div className="bike-detail__header">
        <h2 id="bike-detail-title" ref={titleRef} tabIndex={-1} className="bike-detail__title">
          {bikeId}
        </h2>
        <Link to={closeTo} state={{ focusBikeId: bikeId }} className="card__link">
          Close<span className="sr-only"> bike details</span>
        </Link>
      </div>

      {status === 'error' && !bike && (
        <div role="alert" className="bike-detail__message">
          {error?.status === 404 ? (
            <p>This bike is not registered.</p>
          ) : (
            <>
              <p>Could not load this bike.</p>
              <button type="button" className="button" onClick={reload}>
                Try again
              </button>
            </>
          )}
        </div>
      )}

      {status === 'error' && bike && (
        <div role="alert" className="bike-detail__message">
          <p>Could not refresh this bike. The details below may be out of date.</p>
          <button type="button" className="button" onClick={reload}>
            Try again
          </button>
        </div>
      )}

      {!bike && status === 'loading' && (
        <p role="status" className="loading-text">
          Loading…
        </p>
      )}

      {bike && (
        <>
          <div className="bike-detail__state">
            <StateBadge state={bike.state} />
            <span className="bike-detail__since">
              since <time dateTime={bike.stateChangedAt}>{timeAgo(Date.parse(bike.stateChangedAt))}</time>
            </span>
          </div>

          {summary && (
            <dl className="bike-detail__facts">
              <div>
                <dt>Zone</dt>
                <dd>{summary.zoneName ?? '—'}</dd>
              </div>
              <div>
                <dt>Battery</dt>
                <dd>{summary.batteryLevel == null ? '—' : `${summary.batteryLevel}%`}</dd>
              </div>
              <div>
                <dt>Open tickets</dt>
                <dd>{summary.openTickets}</dd>
              </div>
            </dl>
          )}

          <div>
            <h3 className="bike-detail__subtitle">Lifecycle</h3>
            <ol className="lifecycle">
              {BIKE_STATUS_ORDER.map((state) => (
                <li
                  key={state}
                  className={`lifecycle__step ${state === bike.state ? 'is-current' : ''}`}
                  aria-current={state === bike.state ? 'step' : undefined}
                >
                  {BIKE_STATUS[state].label}
                  {state === bike.state && <span className="lifecycle__now"> · now</span>}
                </li>
              ))}
            </ol>
            <NextStep state={bike.state} allowedEvents={bike.allowedEvents} repairOnTicket={repairOnTicket} />
          </div>

          <BikeActions
            bike={bike}
            onDone={(text) => finish('success', text)}
            onError={(text) => finish('error', text)}
          />

          <p role="status" className={feedback ? `bike-detail__feedback is-${feedback.tone}` : 'sr-only'}>
            {feedback?.text}
          </p>

          <div>
            <h3 className="bike-detail__subtitle">State history</h3>
            <BikeHistory items={history} user={currentUser} />
          </div>
        </>
      )}
    </section>
  )
}
