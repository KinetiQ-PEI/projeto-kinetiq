// BI reports for the analyst (RF13, RF15, RF18, RF19; UC08–UC10).
// TODO (to confirm with the backend team): endpoint path, and how the period is chosen.

import { usesMocks } from './config.js'
import { fromMock, getJson } from './http.js'
import * as mock from '../data/mock/reports.js'

const USE_MOCKS = usesMocks('reports')

/** Monthly report: KPIs, trips per weekday and hour, CO₂ per department and ML patterns. */
export function getReport() {
  return USE_MOCKS ? fromMock(mock.report) : getJson('/reports/monthly')
}
