import { RotateCcw } from 'lucide-react'
import Card from './Card.jsx'
import './CardState.css'

const statusOf = (error) => (error?.status ? ` (error ${error.status})` : '')

/**
 * "Could not load X." + Retry. `refresh`: the card still shows older data, so the text says so and it is
 * announced politely (role="status") instead of as an alert.
 */
export function LoadError({ what, error, onRetry, refresh = false }) {
  return (
    <div className={`load-error ${refresh ? 'load-error--refresh' : ''}`} role={refresh ? 'status' : 'alert'}>
      <p className="load-error__text">
        {refresh ? `Could not refresh ${what}${statusOf(error)}: showing the last data loaded.` : `Could not load ${what}${statusOf(error)}.`}
      </p>
      <button type="button" className="button button--ghost load-error__retry" onClick={onRetry}>
        <RotateCcw size={14} aria-hidden="true" />
        Retry
      </button>
    </div>
  )
}

/**
 * One card's own loading and error states, so a request that fails only affects its card (with its own
 * Retry), never the whole page. `resource` comes from useAsync.
 *
 * Without data yet: a Card with `title` and "Loading…" or the error. With data: `children(data, notice)`,
 * where `notice` is the "could not refresh" message (or null) for the card to show under its title.
 */
export default function CardState({ resource, title, what, children }) {
  const { status, data, error, reload } = resource

  if (data != null) {
    const notice = status === 'error' ? <LoadError what={what} error={error} onRetry={reload} refresh /> : null
    return children(data, notice)
  }

  return (
    <Card title={title}>
      {status === 'error' ? (
        <LoadError what={what} error={error} onRetry={reload} />
      ) : (
        <p role="status" className="loading-text">
          Loading {what}…
        </p>
      )}
    </Card>
  )
}
