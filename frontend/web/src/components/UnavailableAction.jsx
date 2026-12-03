import { useId } from 'react'
import './UnavailableAction.css'

// A button for an action that is not wired yet: disabled, with a visible reason next to it.
export default function UnavailableAction({ children }) {
  const noteId = useId()
  return (
    <span className="unavailable-action">
      <button type="button" className="button" disabled aria-describedby={noteId}>
        {children}
      </button>
      <span id={noteId} className="unavailable-action__note">
        Not available yet
      </span>
    </span>
  )
}
