// Where the data comes from. Set in frontend/web/.env (see .env.example).
const useMocks = import.meta.env.VITE_USE_MOCKS !== 'false'
const realAreas = (import.meta.env.VITE_REAL_API ?? '').split(',').map((area) => area.trim())

/**
 * True if an area (e.g. 'bikes') should use mock data. VITE_USE_MOCKS=false switches every area to the
 * API; VITE_REAL_API=bikes,alerts switches only those, while the rest stays mocked.
 */
export const usesMocks = (area) => useMocks && !realAreas.includes(area)

/**
 * True when no area uses the API (VITE_USE_MOCKS=true and VITE_REAL_API empty). Then there is no Keycloak
 * login and VITE_DEV_ROLE picks a fake user, so the app runs without Docker.
 */
export const onlyMocks = useMocks && realAreas.every((area) => area === '')

export const API_BASE_URL = import.meta.env.VITE_API_BASE_URL ?? '/api'

// Keycloak (realm kinetiq, public client kinetiq-web with Authorization Code + PKCE). See infra/keycloak/.
export const KEYCLOAK = {
  url: import.meta.env.VITE_KEYCLOAK_URL || 'http://localhost:8180',
  realm: import.meta.env.VITE_KEYCLOAK_REALM || 'kinetiq',
  clientId: import.meta.env.VITE_KEYCLOAK_CLIENT_ID || 'kinetiq-web',
}

// Fake network delay for mocks, so loading states are visible during development.
export const MOCK_LATENCY_MS = 300
