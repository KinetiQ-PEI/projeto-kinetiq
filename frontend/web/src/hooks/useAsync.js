import { useCallback, useEffect, useState } from 'react'

/**
 * Runs an async loader and tracks its state.
 * `loader` must be stable (defined outside the component or wrapped in useCallback).
 * While reloading, the previous data is kept, so the page does not flicker.
 * `updatedAt` is when the data last loaded (ms), null until the first success.
 *
 * - `reload()`: the user asked (Retry): status goes to 'loading' until it ends.
 * - `refresh()`: background polling: the status stays as it is until the new result arrives, so a card that
 *   keeps failing does not flash or announce its error again every time.
 */
export default function useAsync(loader) {
  const [state, setState] = useState({ status: 'loading', data: null, error: null, updatedAt: null })
  const [attempt, setAttempt] = useState(0)

  useEffect(() => {
    let cancelled = false
    loader().then(
      (data) => {
        if (!cancelled) setState({ status: 'success', data, error: null, updatedAt: Date.now() })
      },
      (error) => {
        if (!cancelled) setState((previous) => ({ ...previous, status: 'error', error }))
      },
    )
    return () => {
      cancelled = true
    }
  }, [loader, attempt])

  const reload = useCallback(() => {
    setState((previous) => ({ ...previous, status: 'loading', error: null }))
    setAttempt((n) => n + 1)
  }, [])

  const refresh = useCallback(() => setAttempt((n) => n + 1), [])

  return { ...state, reload, refresh }
}
