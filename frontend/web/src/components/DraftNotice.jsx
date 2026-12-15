import { FlaskConical } from 'lucide-react'
import './DraftNotice.css'

// Shown on pages that are still drafts, so nobody takes the sample data for real fleet data.
// `notes`: optional extra lines about what the page still depends on.
export default function DraftNotice({ notes = [] }) {
  return (
    <div className="draft-notice" role="note">
      <p className="draft-notice__main">
        <FlaskConical size={16} aria-hidden="true" />
        <strong>Draft · sample data.</strong> This page is not connected to the API yet and its actions are not
        available.
      </p>
      {notes.length > 0 && (
        <ul className="draft-notice__notes">
          {notes.map((note) => (
            <li key={note}>{note}</li>
          ))}
        </ul>
      )}
    </div>
  )
}
