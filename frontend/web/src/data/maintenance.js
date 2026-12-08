// Labels for maintenance tickets (maintenance_tickets in docs/data-model.md).
export const TICKET_STATUS = {
  OPEN: 'Open',
  CLAIMED: 'Claimed',
  RESOLVED: 'Resolved',
}

// Board order: waiting for a technician, being repaired, done.
export const TICKET_STATUS_ORDER = ['OPEN', 'CLAIMED', 'RESOLVED']

// Who or what opened the ticket (maintenance_tickets.source).
export const TICKET_SOURCES = {
  ML_ANOMALY: 'ML anomaly',
  RULE: 'Rule',
  RIDER_REPORT: 'Rider report',
  OPERATOR: 'Operator',
}

export const TICKET_RESOLUTIONS = {
  REPAIRED: 'Repaired',
  RETIRED: 'Retired',
}
