import { useEffect, useRef } from 'react'

/**
 * Calls `onTick` every `intervalMs` while the browser tab is visible. When the tab is hidden the timer
 * stops (no requests nobody sees); when it is shown again `onTick` runs at once and the timer restarts.
 * `onTick` does not need to be stable: the latest one is always called.
 */
export default function usePolling(onTick, intervalMs) {
  const tick = useRef(onTick)

  useEffect(() => {
    tick.current = onTick
  })

  useEffect(() => {
    let id = null
    const start = () => {
      if (id == null) id = setInterval(() => tick.current(), intervalMs)
    }
    const stop = () => {
      clearInterval(id)
      id = null
    }
    const onVisibilityChange = () => {
      if (document.hidden) {
        stop()
      } else {
        tick.current()
        start()
      }
    }

    if (!document.hidden) start()
    document.addEventListener('visibilitychange', onVisibilityChange)
    return () => {
      stop()
      document.removeEventListener('visibilitychange', onVisibilityChange)
    }
  }, [intervalMs])
}
