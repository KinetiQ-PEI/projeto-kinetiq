import { useEffect, useRef, useState } from 'react'

// Scroll box for content without focusable items (tables without links, charts): when the content is
// wider than the screen, the box becomes focusable so keyboard users can scroll it (WCAG 2.1.1, axe
// scrollable-region-focusable). `className` defaults to the table wrapper style.
export default function ScrollRegion({ label, className = 'table-scroll', children }) {
  const ref = useRef(null)
  const [scrolls, setScrolls] = useState(false)

  useEffect(() => {
    const box = ref.current
    const observer = new ResizeObserver(() => setScrolls(box.scrollWidth > box.clientWidth))
    observer.observe(box)
    return () => observer.disconnect()
  }, [])

  return (
    <div
      ref={ref}
      className={className}
      {...(scrolls && { tabIndex: 0, role: 'region', 'aria-label': `${label} (scrolls sideways)` })}
    >
      {children}
    </div>
  )
}
