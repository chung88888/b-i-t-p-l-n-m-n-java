import { describe, expect, it } from 'vitest'
import { canManagePasswordResets, getPortalPath, isSessionExpired } from '../src/routes/access'

describe('Chọn khu vực từ vai trò đã xác thực', () => {
  it.each(['ADMIN', 'MANAGER', 'STAFF'] as const)('đưa %s đến khu vực vận hành', (role) => {
    expect(getPortalPath([role])).toBe('/quan-tri')
  })

  it('đưa huấn luyện viên đến không gian huấn luyện', () => {
    expect(getPortalPath(['TRAINER'])).toBe('/huan-luyen-vien')
  })

  it('đưa hội viên đến cổng hội viên', () => {
    expect(getPortalPath(['MEMBER'])).toBe('/hoi-vien')
  })

  it('đưa tài khoản chưa có vai trò được hỗ trợ đến trang báo thiếu quyền', () => {
    expect(getPortalPath([])).toBe('/403')
  })

  it('ưu tiên khu vực vận hành nếu tài khoản có cả quyền vận hành và hội viên', () => {
    expect(getPortalPath(['MEMBER', 'STAFF'])).toBe('/quan-tri')
  })
})

describe('Kiểm tra thời hạn phiên', () => {
  const expiresAt = '2026-12-12T08:00:00Z'

  it('chấp nhận phiên trước thời điểm hết hạn', () => {
    expect(isSessionExpired(expiresAt, Date.parse(expiresAt) - 1)).toBe(false)
  })

  it('hết hạn khi đến đúng thời điểm máy chủ trả về', () => {
    expect(isSessionExpired(expiresAt, Date.parse(expiresAt))).toBe(true)
  })

  it('từ chối thời điểm không thể đọc', () => {
    expect(isSessionExpired('invalid', 0)).toBe(true)
  })
})

describe('Quyền hiển thị hàng đợi khôi phục', () => {
  it.each(['ADMIN', 'MANAGER'] as const)('hiện với %s', (role) => {
    expect(canManagePasswordResets([role])).toBe(true)
  })

  it.each(['STAFF', 'TRAINER', 'MEMBER'] as const)('ẩn với %s', (role) => {
    expect(canManagePasswordResets([role])).toBe(false)
  })
})
