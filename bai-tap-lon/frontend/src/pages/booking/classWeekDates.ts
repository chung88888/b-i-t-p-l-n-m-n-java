import { toClubInstant } from '../../services/clubTime'

function calendarDate(date: string) {
  return new Date(`${date}T00:00:00Z`)
}

export function shiftClassDate(date: string, offset: number) {
  const result = calendarDate(date)
  result.setUTCDate(result.getUTCDate() + offset)
  return result.toISOString().slice(0, 10)
}

export function classWeek(date: string) {
  const daysSinceMonday = (calendarDate(date).getUTCDay() + 6) % 7
  const monday = shiftClassDate(date, -daysSinceMonday)
  return {
    days: Array.from({ length: 7 }, (_, index) => shiftClassDate(monday, index)),
    from: toClubInstant(`${monday}T00:00`),
    to: toClubInstant(`${shiftClassDate(monday, 7)}T00:00`),
  }
}
