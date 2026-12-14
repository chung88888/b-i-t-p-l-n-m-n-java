import { clubInputTime } from '../../services/clubTime'
import type { AccessWindow } from '../../services/coreTypes'

function minutes(clock: string) {
  const [hour, minute] = clock.split(':').map(Number)
  return hour * 60 + minute
}

export function pickupWindows(value: string, openingHours: AccessWindow[]) {
  const date = value.slice(0, 10)
  const weekday = new Date(`${date}T00:00:00Z`).getUTCDay()
  return openingHours.filter((window) => window.weekday === (weekday === 0 ? 7 : weekday))
}

export function validatePickup(value: string, openingHours: AccessWindow[] | undefined, now = Date.now()) {
  if (!/^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}$/.test(value) || value > '9998-12-31T23:59') return 'Chọn ngày và giờ nhận món hợp lệ.'
  const instant = Date.parse(`${value}+07:00`)
  if (!Number.isFinite(instant) || clubInputTime(new Date(instant).toISOString()) !== value) {
    return 'Chọn ngày và giờ nhận món hợp lệ.'
  }
  if (instant <= now) return 'Giờ nhận món phải ở tương lai.'
  if (openingHours) {
    const minute = minutes(value.slice(11))
    const open = pickupWindows(value, openingHours).some((window) => minutes(window.opensAt) <= minute && minute < minutes(window.closesAt))
    if (!open) return 'Chọn giờ nhận món trong khung giờ mở cửa.'
  }
  return undefined
}
