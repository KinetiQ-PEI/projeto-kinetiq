import { useEffect, useState } from 'react'

/**
 * The current time (ms), updated every `intervalMs`, so ages ("Last seen 2 min ago") keep growing even when
 * no new data arrives (e.g. the network is down). `clock` gives the time: Date.now by default. `subscribe`
 * (optional) is called with a listener to run when the clock itself changes (e.g. clock.js onClockChange), so
 * the time is corrected at once instead of at the next tick; it returns the unsubscribe.
 */
export default function useNow(intervalMs, clock = Date.now, subscribe = null) {
  const [now, setNow] = useState(clock)

  useEffect(() => {
    const update = () => setNow(clock())
    const id = setInterval(update, intervalMs)
    const unsubscribe = subscribe?.(update)
    return () => {
      clearInterval(id)
      unsubscribe?.()
    }
  }, [intervalMs, clock, subscribe])

  return now
}
