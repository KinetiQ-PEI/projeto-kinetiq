// Fake users and modules for the Users & modules page (RF24, RF25).
// Ids match the rest of the mocks: op-01 is the signed-in user (services/session.js), tech-01 and tech-02
// appear in the maintenance tickets and bike history, rider-118 is on a trip with MB-2026-042.
// TODO (to confirm with the backend): users come from Keycloak; the shape below is a proposal.

const MINUTE = 60 * 1000
const minutesAgo = (n) => new Date(Date.now() - n * MINUTE).toISOString()

function user(id, name, role, department, status, lastActiveMinutesAgo) {
  const email = `${name.normalize('NFD').replace(/[̀-ͯ]/g, '').toLowerCase().replace(' ', '.')}@campus-aveiro.example`
  return { id, name, email, role, department, status, lastActiveAt: lastActiveMinutesAgo == null ? null : minutesAgo(lastActiveMinutesAgo) }
}

export const users = [
  user('op-01', 'Rita Almeida', 'FLEET_OPERATOR', 'Facilities', 'ACTIVE', 0),
  user('tech-01', 'Tiago Ferreira', 'MAINTENANCE_TECHNICIAN', 'Workshop', 'ACTIVE', 12),
  user('tech-02', 'Inês Rocha', 'MAINTENANCE_TECHNICIAN', 'Workshop', 'ACTIVE', 60),
  user('analyst-01', 'Miguel Santos', 'FLEET_ANALYST', 'Sustainability', 'ACTIVE', 26 * 60),
  user('rider-118', 'Pedro Nunes', 'RIDER', 'Engineering', 'ACTIVE', 14),
  user('rider-204', 'Sofia Lopes', 'RIDER', 'Research', 'INVITED', null),
]

// Value-added modules for this fleet. `audience`: roles that see the module when it is on.
export const modules = [
  {
    key: 'CO2_TRACKING',
    name: 'CO₂ footprint tracking',
    description: 'CO₂ avoided per trip, per rider and for the fleet, compared with equivalent car trips.',
    enabled: true,
    audience: ['FLEET_ANALYST', 'RIDER'],
  },
  {
    key: 'USAGE_ANALYTICS',
    name: 'Usage & rider analytics',
    description: 'Trip patterns, energy use per trip and utilization by zone and department.',
    enabled: true,
    audience: ['FLEET_OPERATOR', 'FLEET_ANALYST'],
  },
  {
    key: 'ANOMALY_DETECTION',
    name: 'Anomaly detection (ML)',
    description: 'Spots unusual battery drain, motor or brake wear and opens maintenance tickets.',
    enabled: true,
    audience: ['MAINTENANCE_TECHNICIAN', 'FLEET_ANALYST'],
  },
  {
    key: 'BI_REPORTS',
    name: 'BI reports',
    description: 'Heatmaps, peak hours and turnaround times, exportable as PDF or CSV.',
    enabled: true,
    audience: ['FLEET_ANALYST'],
  },
  {
    key: 'DEMAND_FORECASTING',
    name: 'Demand forecasting (ML)',
    description: 'Predicts shortages and surpluses per hub for the next 4 or 24 hours.',
    enabled: false,
    audience: [],
    note: 'Not yet available for this fleet',
  },
]
