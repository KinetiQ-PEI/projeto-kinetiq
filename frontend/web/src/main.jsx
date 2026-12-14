import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import { BrowserRouter } from 'react-router-dom'
import './styles/tokens.css'
import './styles/global.css'
import './styles/forms.css'
import './styles/table.css'
import App from './App.jsx'
import StatusScreen from './components/StatusScreen.jsx'
import { authEnabled, initAuth } from './services/auth.js'
import { startSession } from './services/session.js'

const root = createRoot(document.getElementById('root'))

// Sign in first (Keycloak page, then back here), so the app always mounts with a user and a token.
if (authEnabled) {
  root.render(
    <StatusScreen title="Signing in">
      <p role="status">Checking your KinetiQ session…</p>
    </StatusScreen>,
  )
}

initAuth().then(
  () => {
    startSession()
    root.render(
      <StrictMode>
        <BrowserRouter>
          <App />
        </BrowserRouter>
      </StrictMode>,
    )
  },
  (error) => {
    console.error('Keycloak sign-in failed', error)
    root.render(
      <StatusScreen title="Could not sign in">
        <p role="alert">The sign-in service is not responding. Check that Keycloak is running, then try again.</p>
        <button type="button" className="button button--primary" onClick={() => window.location.reload()}>
          Try again
        </button>
      </StatusScreen>,
    )
  },
)
