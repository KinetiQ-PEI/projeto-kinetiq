// User-facing text for a failed action. 403/409 come from the Fleet Management state machine.
export function describeActionError(error, bikeId, action) {
  if (error?.status === 403) return `You are not allowed to ${action} for ${bikeId}.`
  if (error?.status === 409) {
    return `Could not ${action}: ${bikeId} changed state in the meantime. Check its current state and try again.`
  }
  return `Could not ${action} for ${bikeId}. Try again.`
}

// User-facing text for a failed claim or resolve (Fleet Management MaintenanceService). `action` is 'claim',
// 'repair' or 'retire' (resolve as REPAIRED or RETIRED). The API only gives the status, so the text names the
// likely cause for each action.
export function describeTicketError(error, code, action) {
  const status = error?.status
  if (action === 'claim') {
    if (status === 403) return `Could not claim ${code}: only maintenance technicians can claim tickets.`
    if (status === 409) return `${code} has already been claimed by another technician.`
    return `Could not claim ${code}. Try again.`
  }
  if (status === 403) {
    return action === 'retire'
      ? `Could not resolve ${code}: only the technician who claimed it can resolve it, and only a fleet operator can retire a bike that is not in maintenance.`
      : `Could not resolve ${code}: only the technician who claimed it can resolve it.`
  }
  if (status === 409) {
    return action === 'retire'
      ? `Could not retire the bike of ${code}: it is in use, so the trip must end first. Or the ticket changed in the meantime.`
      : `Could not resolve ${code}: the ticket or its bike changed in the meantime.`
  }
  return `Could not resolve ${code}. Try again.`
}
