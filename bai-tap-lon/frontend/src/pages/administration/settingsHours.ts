import type { AccessWindow } from '../../services/coreTypes'

export const weekdays = ['Thứ hai', 'Thứ ba', 'Thứ tư', 'Thứ năm', 'Thứ sáu', 'Thứ bảy', 'Chủ nhật']
export const openingPattern = '(?:[01][0-9]|2[0-3]):[0-5][0-9]'
export const closingPattern = `(?:${openingPattern}|24:00)`

const opensAt = new RegExp(`^${openingPattern}$`)
const closesAt = new RegExp(`^${closingPattern}$`)

export function validateClubHours(windows: AccessWindow[]) {
  if (windows.length > 70) return 'Phòng tập có thể có tối đa 70 khung giờ mỗi tuần.'
  const sorted = [...windows].sort((a, b) => a.weekday - b.weekday || a.opensAt.localeCompare(b.opensAt))
  for (const [index, window] of sorted.entries()) {
    const day = weekdays[window.weekday - 1]
    if (!day || !opensAt.test(window.opensAt) || !closesAt.test(window.closesAt)) return 'Nhập giờ mở và đóng cửa hợp lệ theo định dạng HH:mm.'
    if (window.opensAt >= window.closesAt) return `${day}: Giờ mở phải trước giờ đóng trong cùng ngày.`
    const earlier = sorted[index - 1]
    if (earlier?.weekday === window.weekday && earlier.closesAt > window.opensAt) return `${day}: Các khung giờ không được giao nhau.`
  }
  return undefined
}
