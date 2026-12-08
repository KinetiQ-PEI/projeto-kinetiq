import logo from '../assets/logo.png'
import './StatusScreen.css'

// Full-page message shown instead of the dashboard (no access, sign-in failed, signing in). `children` is the
// text and the action below the title.
export default function StatusScreen({ title, children }) {
  return (
    <main className="status-screen">
      <div className="card status-screen__card">
        <img src={logo} alt="KinetiQ" className="status-screen__logo" />
        <h1 className="status-screen__title">{title}</h1>
        {children}
      </div>
    </main>
  )
}
