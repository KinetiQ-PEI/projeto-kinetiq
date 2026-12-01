// User-facing text for a failed action. 403/409 come from the Fleet Management state machine.
export function describeActionError(error, bikeId, action) {
  if (error?.status === 403) return `You are not allowed to ${action} for ${bikeId}.`
  if (error?.status === 409) {
    return `Could not ${action}: ${bikeId} changed state (it may already be in maintenance or retired). Refresh and try again.`
  }
  return `Could not ${action} for ${bikeId}. Try again.`
}
