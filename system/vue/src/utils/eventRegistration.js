// Reject old event responses instead of displaying missing registration counts.
export function hasRegistrationVersion(data) {
  return Number.isInteger(data?.registrationVersion) && data.registrationVersion >= 3;
}

export function hasRegistrationData(data) {
  return hasRegistrationVersion(data) && Array.isArray(data.list)
    && data.list.every(event => Number.isInteger(event.capacity) && event.capacity >= 0
      && Number.isInteger(event.registeredCount) && event.registeredCount >= 0
      && [0, 1].includes(event.registrationOpen)
      && (event.capacity === 0 || typeof event.registrationDeadline === 'string'));
}
