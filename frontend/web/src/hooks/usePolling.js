import { useEffect, useRef } from 'react'

/**
 * Calls `onTick` again `intervalMs` after the previous call ended, while the browser tab is visible.
 * `onTick` may return a promise: the next call is only scheduled once it settles (resolved or rejected), so a
 * slow response is never overtaken by the next poll and requests never pile up.
 * When the tab is hidden no new call is scheduled; when it is shown again `onTick` runs at once (unless a call
 * is still running: then the next one is scheduled when it ends).
 * `onTick` does not need to be stable: the latest one is always called.
 */
export default function usePolling(onTick, intervalMs) {
  const tick = useRef(onTick)

  useEffect(() => {
    tick.current = onTick
  })

  useEffect(() => {
    let timer = null
    let running = false
    let stopped = false

    const schedule = () => {
      clearTimeout(timer)
      timer = null
      if (!stopped && !document.hidden) timer = setTimeout(run, intervalMs)
    }

    async function run() {
      timer = null
      running = true
      try {
        await tick.current()
      } catch {
        // The caller shows its own errors; polling just goes on.
      } finally {
        running = false
        schedule()
      }
    }

    const onVisibilityChange = () => {
      if (document.hidden) {
        clearTimeout(timer)
        timer = null
      } else if (!running) {
        clearTimeout(timer)
        run()
      }
    }

    schedule()
    document.addEventListener('visibilitychange', onVisibilityChange)
    return () => {
      stopped = true
      clearTimeout(timer)
      document.removeEventListener('visibilitychange', onVisibilityChange)
    }
  }, [intervalMs])
}
