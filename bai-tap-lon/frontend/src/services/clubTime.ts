const clubZone = 'Asia/Ho_Chi_Minh'
const dayFormat = new Intl.DateTimeFormat('en-CA', { timeZone: clubZone, year: 'numeric', month: '2-digit', day: '2-digit' })
const momentFormat = new Intl.DateTimeFormat('vi-VN', { timeZone: clubZone, dateStyle: 'short', timeStyle: 'short' })
const localInputFormat = new Intl.DateTimeFormat('en-CA', { timeZone: clubZone, year: 'numeric', month: '2-digit', day: '2-digit', hour: '2-digit', minute: '2-digit', hourCycle: 'h23' })

export function vietnamDate(date = new Date()) {
  const fields = Object.fromEntries(dayFormat.formatToParts(date).map(({ type, value }) => [type, value]))
  return `${fields.year}-${fields.month}-${fields.day}`
}

export function toClubInstant(dateTime: string) {
  return new Date(`${dateTime}+07:00`).toISOString()
}

export function formatClubTime(value: string) {
  return momentFormat.format(new Date(value))
}

export function clubInputTime(value: string) {
  const fields = Object.fromEntries(localInputFormat.formatToParts(new Date(value)).map(({ type, value }) => [type, value]))
  return `${fields.year}-${fields.month}-${fields.day}T${fields.hour}:${fields.minute}`
}

export function displayDate(value?: string | null) {
  return value ? value.split('-').reverse().join('/') : '—'
}

export function displayMoney(value: string | number) {
  return `${new Intl.NumberFormat('vi-VN').format(BigInt(value))} ₫`
}
