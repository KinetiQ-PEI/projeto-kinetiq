import { API_BASE_URL, MOCK_LATENCY_MS } from './config.js'
import { getAccessToken, signInAgain } from './auth.js'

/** Error from the API Gateway, with the HTTP status (e.g. 403, 409). */
export class ApiError extends Error {
  constructor(method, path, status) {
    super(`${method} ${path} failed with ${status}`)
    this.status = status
  }
}

// Every request carries the Keycloak access token, renewed first if it is about to expire (auth.js).
// A 401 (no token, or one the API no longer accepts) goes back to the login.
async function request(method, path, body) {
  const token = await getAccessToken()
  const response = await fetch(`${API_BASE_URL}${path}`, {
    method,
    headers: {
      Accept: 'application/json',
      ...(body && { 'Content-Type': 'application/json' }),
      ...(token && { Authorization: `Bearer ${token}` }),
    },
    body: body && JSON.stringify(body),
  })
  if (response.status === 401) {
    const redirecting = signInAgain()
    if (redirecting) return redirecting
  }
  if (!response.ok) {
    throw new ApiError(method, path, response.status)
  }
  return response.status === 204 ? null : response.json()
}

/** GET a JSON resource from the API Gateway. Throws on non-2xx responses. */
export function getJson(path) {
  return request('GET', path)
}

/** POST JSON to the API Gateway. Throws on non-2xx responses. */
export function postJson(path, body) {
  return request('POST', path, body)
}

/** Resolve a mock value after a short delay, as a copy (callers may mutate it). */
export async function fromMock(value) {
  await new Promise((resolve) => setTimeout(resolve, MOCK_LATENCY_MS))
  return structuredClone(value)
}
