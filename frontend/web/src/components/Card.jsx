import { useId } from 'react'
import './Card.css'

// White panel with a title row (title + optional meta text or action link).
// `notice`: optional message under the title (e.g. "could not refresh", "sample data").
export default function Card({ title, meta, action, notice, className = '', children }) {
  const titleId = useId()
  return (
    <section className={`card card--panel ${className}`} aria-labelledby={titleId}>
      <div className="card__header">
        <h2 id={titleId} className="card__title">
          {title}
        </h2>
        {meta && <span className="card__meta">{meta}</span>}
        {action}
      </div>
      {notice}
      {children}
    </section>
  )
}
