// Login with Keycloak (RF24, RNF08): Authorization Code + PKCE on the Keycloak login page (realm kinetiq,
// public client kinetiq-web). There is no login page of our own.
//
// When only mocks are used (VITE_USE_MOCKS=true and VITE_REAL_API empty) Keycloak is not used at all, so the
// app runs without Docker; session.js then takes the fake user from VITE_DEV_ROLE.

import Keycloak from 'keycloak-js'
import { KEYCLOAK, onlyMocks } from './config.js'

export const authEnabled = !onlyMocks

const keycloak = authEnabled ? new Keycloak(KEYCLOAK) : null

// After a 401 the app goes back to the login. If the API still answers 401 right after a fresh login (e.g. the
// backend does not accept this Keycloak's tokens), it stops there and shows the error instead of looping.
const RELOGIN_KEY = 'kinetiq.reloginAt'
const RELOGIN_GUARD_MS = 60_000

// A promise that never settles: the browser is leaving for the Keycloak page, so callers just wait.
const leaving = () => new Promise(() => {})

/**
 * Start the login before the app is mounted: signs in on the Keycloak page if there is no session yet.
 * Rejects if Keycloak cannot be reached (checked first, so the app can say so instead of the browser
 * showing a connection error on the Keycloak page).
 */
export async function initAuth() {
  if (!keycloak) return
  // no-cors: only whether Keycloak answers matters, not the body. A network error rejects.
  await fetch(`${KEYCLOAK.url}/realms/${encodeURIComponent(KEYCLOAK.realm)}/.well-known/openid-configuration`, {
    mode: 'no-cors',
    signal: AbortSignal.timeout(8000),
  })
  await keycloak.init({
    onLoad: 'login-required',
    pkceMethod: 'S256',
    // The session iframe needs third-party cookies, which browsers block; tokens are checked on each request.
    checkLoginIframe: false,
  })
}

/** Claims of the access token (sub, given_name, realm_access...), or null without Keycloak. */
export function tokenClaims() {
  return keycloak?.tokenParsed ?? null
}

/**
 * A valid access token for the Authorization header, renewed when it has less than 30 s left (it lasts
 * 15 min). If it can no longer be renewed (the Keycloak session ended), goes back to the login.
 * Null without Keycloak.
 */
export async function getAccessToken() {
  if (!keycloak) return null
  try {
    await keycloak.updateToken(30)
  } catch {
    await keycloak.login()
    return leaving()
  }
  return keycloak.token
}

/**
 * The API answered 401: go back to the login and return a promise that never settles. Returns null (do
 * nothing) without Keycloak, or when that already happened less than a minute ago.
 */
export function signInAgain() {
  if (!keycloak) return null
  const last = Number(sessionStorage.getItem(RELOGIN_KEY))
  if (Date.now() - last < RELOGIN_GUARD_MS) return null
  sessionStorage.setItem(RELOGIN_KEY, String(Date.now()))
  keycloak.login()
  return leaving()
}

/** End the Keycloak session and come back to the dashboard, which asks to sign in again. */
export function signOut() {
  sessionStorage.removeItem(RELOGIN_KEY)
  return keycloak?.logout({ redirectUri: `${window.location.origin}/` })
}
