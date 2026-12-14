import { useEffect, useId, useRef, useState } from 'react'
import { ChevronDown, LogOut } from 'lucide-react'
import { ACTOR_ROLES } from '../data/lifecycle.js'
import { authEnabled, signOut } from '../services/auth.js'
import './UserMenu.css'

// The signed-in user in the top bar: a button with the initials opens a panel with the name, the role and
// "Sign out" (Keycloak logout). Disclosure pattern: Escape or a click outside closes it, and Escape returns
// focus to the button. With only mocks there is no Keycloak session, so the panel says so instead.
export default function UserMenu({ user }) {
  const [open, setOpen] = useState(false)
  const panelId = useId()
  const rootRef = useRef(null)
  const buttonRef = useRef(null)
  const roleLabel = ACTOR_ROLES[user.role] ?? user.role

  useEffect(() => {
    if (!open) return undefined
    const closeOutside = (event) => {
      if (!rootRef.current?.contains(event.target)) setOpen(false)
    }
    const closeOnEscape = (event) => {
      if (event.key !== 'Escape') return
      setOpen(false)
      buttonRef.current?.focus()
    }
    document.addEventListener('pointerdown', closeOutside)
    document.addEventListener('keydown', closeOnEscape)
    return () => {
      document.removeEventListener('pointerdown', closeOutside)
      document.removeEventListener('keydown', closeOnEscape)
    }
  }, [open])

  // Tabbing out of the panel closes it too.
  function handleBlur(event) {
    if (!rootRef.current?.contains(event.relatedTarget)) setOpen(false)
  }

  return (
    <div className="user-menu" ref={rootRef} onBlur={handleBlur}>
      <button
        ref={buttonRef}
        type="button"
        className="user-menu__button"
        aria-expanded={open}
        aria-controls={panelId}
        title={`${user.name} · ${roleLabel}`}
        onClick={() => setOpen((value) => !value)}
      >
        <span className="user-menu__avatar" aria-hidden="true">
          {user.initials}
        </span>
        <span className="sr-only">
          Account: {user.name}, {roleLabel}
        </span>
        <ChevronDown size={16} aria-hidden="true" className="user-menu__chevron" />
      </button>

      <div id={panelId} className="user-menu__panel" hidden={!open}>
        <p className="user-menu__name">{user.name}</p>
        <p className="user-menu__role">{roleLabel}</p>
        {authEnabled ? (
          <button type="button" className="button user-menu__sign-out" onClick={() => signOut()}>
            <LogOut size={16} aria-hidden="true" />
            Sign out
          </button>
        ) : (
          <p className="user-menu__hint">Development user (mock data only). Change it with VITE_DEV_ROLE.</p>
        )}
      </div>
    </div>
  )
}
