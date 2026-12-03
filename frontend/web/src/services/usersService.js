// Users of the organization and its modules (RF24, RF25; UC04).
// TODO (to confirm with the backend team): endpoint paths are a proposal. Users come from Keycloak.

import { usesMocks } from './config.js'
import { fromMock, getJson } from './http.js'
import * as mock from '../data/mock/users.js'

const USE_MOCKS = usesMocks('users')

/** Users with role, department, status and last activity. */
export function listUsers() {
  return USE_MOCKS ? fromMock(mock.users) : getJson('/users')
}

/** Modules of this fleet, with whether they are on and which roles see them. */
export function listModules() {
  return USE_MOCKS ? fromMock(mock.modules) : getJson('/modules')
}
