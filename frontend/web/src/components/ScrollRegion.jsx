import { useEffect, useRef, useState } from 'react'

// .table-scroll wrapper for tables without links: when the table is wider than the screen, the box
// becomes focusable so keyboard users can scroll it (WCAG 2.1.1, axe scrollable-region-focusable).
export default function ScrollRegion({ label, children }) {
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
      className="table-scroll"
      {...(scrolls && { tabIndex: 0, role: 'region', 'aria-label': `${label} (scrolls sideways)` })}
    >
      {children}
    </div>
  )
}
