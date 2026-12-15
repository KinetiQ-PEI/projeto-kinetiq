import { useEffect, useId, useRef } from 'react'
import './ConfirmDialog.css'

// Modal confirmation for actions with operational impact (RNF05).
// Uses the native <dialog>: focus stays inside, Esc cancels, and focus returns to the button that opened it.
// Initial focus goes to the first field in `children`, or to "Cancel" when there are none ("Cancel" comes
// before the confirm button), so Enter never confirms by accident. `tone="danger"` is for actions that cannot be undone.
export default function ConfirmDialog({
  open,
  title,
  children,
  confirmLabel,
  busy,
  confirmDisabled = false,
  tone = 'primary',
  onConfirm,
  onCancel,
}) {
  const ref = useRef(null)
  const titleId = useId()

  useEffect(() => {
    const dialog = ref.current
    if (!dialog) return
    if (open && !dialog.open) dialog.showModal()
    if (!open && dialog.open) dialog.close()
  }, [open])

  return (
    <dialog
      ref={ref}
      className="confirm-dialog"
      aria-labelledby={titleId}
      onCancel={(event) => {
        event.preventDefault()
        if (!busy) onCancel()
      }}
    >
      <h2 id={titleId} className="confirm-dialog__title">
        {title}
      </h2>
      <div className="confirm-dialog__body">{children}</div>
      <div className="confirm-dialog__actions">
        <button type="button" className="button" onClick={onCancel} disabled={busy}>
          Cancel
        </button>
        <button
          type="button"
          className={tone === 'danger' ? 'button confirm-dialog__confirm--danger' : 'button button--primary'}
          onClick={onConfirm}
          disabled={busy || confirmDisabled}
        >
          {busy ? 'Working…' : confirmLabel}
        </button>
      </div>
    </dialog>
  )
}
