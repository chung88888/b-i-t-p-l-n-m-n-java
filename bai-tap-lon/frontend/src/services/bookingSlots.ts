import type { TimeSlot } from './bookingTypes'

export function ptSessionChoices(windows: TimeSlot[], durationMinutes: number): TimeSlot[] {
  return windows.flatMap(({ startAt, endAt }) => {
    const sessionEnd = Date.parse(startAt) + durationMinutes * 60_000
    if (sessionEnd > Date.parse(endAt)) return []
    return [{ startAt, endAt: new Date(sessionEnd).toISOString() }]
  })
}
