import { FlaskConical } from 'lucide-react'
import './SampleDataNote.css'

// Small note for one card or control whose data is still fake while the rest of the page is real.
export default function SampleDataNote({ children }) {
  return (
    <p className="sample-note" role="note">
      <FlaskConical size={14} aria-hidden="true" />
      <span>
        <strong>Sample data.</strong> {children}
      </span>
    </p>
  )
}
