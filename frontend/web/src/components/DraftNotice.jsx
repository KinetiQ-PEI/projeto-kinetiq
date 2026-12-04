import { FlaskConical } from 'lucide-react'
import './DraftNotice.css'

// Shown on pages that are still drafts, so nobody takes the sample data for real fleet data.
export default function DraftNotice() {
  return (
    <p className="draft-notice" role="note">
      <FlaskConical size={16} aria-hidden="true" />
      <strong>Draft · sample data.</strong> This page is not connected to the API yet and its actions are not
      available.
    </p>
  )
}
