import { useCallback, useEffect, useRef, useState } from 'react'

/**
 * Runs an async loader and tracks its state.
 * `loader` must be stable (defined outside the component or wrapped in useCallback).
 * While reloading, the previous data is kept, so the page does not flicker.
 * `updatedAt` is when the data last loaded (ms), null until the first success.
 *
 * - `reload()`: the user asked (Retry): status goes to 'loading' until it ends.
 * - `refresh()`: load again now (e.g. after an action), dropping a load still on its way. The status stays as
 *   it is until the new result arrives, so a card that keeps failing does not flash or announce its error
 *   again every time.
 * - `poll()`: like refresh(), but a load still on its way is never dropped: it is waited for instead. Returns
 *   a promise that resolves (never rejects) when that load ends, so polls can be chained (usePolling).
 */
export default function useAsync(loader) {
  const [state, setState] = useState({ status: 'loading', data: null, error: null, updatedAt: null })
  const [attempt, setAttempt] = useState(0)
  const loading = useRef(false)
  const waiting = useRef([]) // resolve functions of poll() calls, run when the current load ends

  useEffect(() => {
    let cancelled = false
    loading.current = true
    const settle = () => {
      if (cancelled) return // a newer load took over: the waiters wait for that one
      loading.current = false
      const done = waiting.current
      waiting.current = []
      done.forEach((resolve) => resolve())
    }
    loader().then(
      (data) => {
        if (!cancelled) setState({ status: 'success', data, error: null, updatedAt: Date.now() })
        settle()
      },
      (error) => {
        if (!cancelled) setState((previous) => ({ ...previous, status: 'error', error }))
        settle()
      },
    )
    return () => {
      cancelled = true
    }
  }, [loader, attempt])

  // Unmounted: nobody will load again, so nobody keeps waiting.
  useEffect(
    () => () => {
      waiting.current.forEach((resolve) => resolve())
      waiting.current = []
    },
    [],
  )

  const reload = useCallback(() => {
    setState((previous) => ({ ...previous, status: 'loading', error: null }))
    setAttempt((n) => n + 1)
  }, [])

  const refresh = useCallback(() => setAttempt((n) => n + 1), [])

  const poll = useCallback(() => {
    const ended = new Promise((resolve) => waiting.current.push(resolve))
    if (!loading.current) setAttempt((n) => n + 1)
    return ended
  }, [])

  return { ...state, reload, refresh, poll }
}
