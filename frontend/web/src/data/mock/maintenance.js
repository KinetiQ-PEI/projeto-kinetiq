// Fake maintenance tickets, shaped like maintenance_tickets (docs/data-model.md) in camelCase.
// They match the bikes mock: MB-2026-055 and MB-2026-061 have one unresolved ticket each, and the
// resolved ones are the repairs and retirement in the bikes' state history.
//
// TODO (to confirm with the backend):
// - `source` is not in docs/data-model.md yet (it is in the SQL migration).
// - `assignedToName`: the table only stores the Keycloak id; the API would add the name.

const DAY = 24 * 60 * 60 * 1000
const daysAgo = (n) => (n == null ? null : new Date(Date.now() - n * DAY).toISOString())

export function newTicket(code, bikeId, source, severity, title) {
  return ticket(code, bikeId, source, severity, title, 'OPEN', 0)
}

function ticket(code, bikeId, source, severity, title, status, opened, extra = {}) {
  const { assignedTo = null, assignedToName = null, claimed, resolved, resolution = null, details = null } = extra
  return {
    ticketId: `00000000-0000-4000-8000-00000000${code.slice(2)}`,
    code,
    bikeId,
    alertId: null,
    source,
    severity,
    title,
    details,
    status,
    assignedTo,
    assignedToName,
    resolution,
    openedAt: daysAgo(opened),
    claimedAt: daysAgo(claimed),
    resolvedAt: daysAgo(resolved),
  }
}

const tiago = { assignedTo: 'tech-01', assignedToName: 'Tiago Ferreira' }
const ines = { assignedTo: 'tech-02', assignedToName: 'Inês Rocha' }

export const tickets = [
  ticket('T-0001', 'MB-2026-004', 'RIDER_REPORT', 'WARNING', 'Frame damage after fall', 'RESOLVED', 275, {
    ...tiago, claimed: 274, resolved: 272, resolution: 'RETIRED', details: 'Frame cracked, not repairable',
  }),
  ticket('T-0002', 'MB-2026-061', 'OPERATOR', 'WARNING', 'Battery not holding charge', 'RESOLVED', 184, {
    ...ines, claimed: 183, resolved: 180, resolution: 'REPAIRED', details: 'Battery pack replaced',
  }),
  ticket('T-0003', 'MB-2026-061', 'ML_ANOMALY', 'CRITICAL', 'Motor controller fault', 'CLAIMED', 45, {
    ...tiago, claimed: 44, details: 'Waiting for part',
  }),
  ticket('T-0004', 'MB-2026-055', 'OPERATOR', 'WARNING', 'Brakes squeaking', 'OPEN', 12),
]
