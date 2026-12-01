// Labels for the bike lifecycle (RF06). Keys match the Fleet Management API (LifecycleEvent, ActorRole).
export const LIFECYCLE_EVENTS = {
  START_TRIP: 'Start trip',
  END_TRIP: 'End trip',
  SEND_TO_MAINTENANCE: 'Send to maintenance',
  COMPLETE_REPAIR: 'Complete repair',
  RETIRE: 'Retire bike',
}

export const ACTOR_ROLES = {
  RIDER: 'Rider',
  FLEET_OPERATOR: 'Fleet operator',
  MAINTENANCE_TECHNICIAN: 'Technician',
  FLEET_ANALYST: 'Fleet analyst',
  SYSTEM: 'System',
}
