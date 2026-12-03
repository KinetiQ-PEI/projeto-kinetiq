// Where the data comes from. Set in frontend/web/.env (see .env.example).
const useMocks = import.meta.env.VITE_USE_MOCKS !== 'false'
const realAreas = (import.meta.env.VITE_REAL_API ?? '').split(',').map((area) => area.trim())

/**
 * True if an area (e.g. 'bikes') should use mock data. VITE_USE_MOCKS=false switches every area to the
 * API; VITE_REAL_API=bikes,alerts switches only those, while the rest stays mocked.
 */
export const usesMocks = (area) => useMocks && !realAreas.includes(area)

export const API_BASE_URL = import.meta.env.VITE_API_BASE_URL ?? '/api'

// Fake network delay for mocks, so loading states are visible during development.
export const MOCK_LATENCY_MS = 300
