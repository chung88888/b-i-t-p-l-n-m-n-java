import { describe, expect, it } from 'vitest'
import { toClubInstant, vietnamDate } from '../src/services/clubTime'
import { canOperate } from '../src/routes/coreAccess'
import { ptSessionChoices } from '../src/services/bookingSlots'

describe('Ngày giờ phòng tập', () => {
  it('chỉ đặt 60 phút đầu của khoảng trống kéo dài nhiều giờ', () => {
    expect(ptSessionChoices([{ startAt: '2026-12-12T02:00:00Z', endAt: '2026-12-12T10:00:00Z' }], 60))
      .toEqual([{ startAt: '2026-12-12T02:00:00Z', endAt: '2026-12-12T03:00:00.000Z' }])
  })

  it('chỉ hiển thị lựa chọn vừa trong khoảng trống', () => {
    expect(ptSessionChoices([
      { startAt: '2026-12-12T02:00:00Z', endAt: '2026-12-12T02:45:00Z' },
      { startAt: '2026-12-12T03:00:00Z', endAt: '2026-12-12T04:00:00Z' },
    ], 60)).toEqual([{ startAt: '2026-12-12T03:00:00Z', endAt: '2026-12-12T04:00:00.000Z' }])
  })

  it('gửi lịch Việt Nam dưới dạng UTC bất kể múi giờ máy', () => {
    expect(toClubInstant('2026-12-12T07:30')).toBe('2026-12-12T00:30:00.000Z')
  })

  it('đổi sang đúng ngày địa phương qua nửa đêm UTC+7', () => {
    expect(vietnamDate(new Date('2026-12-11T17:00:00Z'))).toBe('2026-12-12')
  })
})

describe('Quyền tác vụ tại quầy', () => {
  it('cho quản lý và nhân viên có quyền thao tác tại quầy', () => {
    expect(canOperate({ roles: ['MANAGER'], permissions: [] }, 'CHECKIN_WRITE')).toBe(true)
    expect(canOperate({ roles: ['STAFF'], permissions: ['CHECKIN_WRITE'] }, 'CHECKIN_WRITE')).toBe(true)
  })

  it('ẩn thao tác khi nhân viên thiếu quyền hoặc người dùng chỉ có vai trò hội viên', () => {
    expect(canOperate({ roles: ['STAFF'], permissions: [] }, 'CHECKIN_WRITE')).toBe(false)
    expect(canOperate({ roles: ['MEMBER'], permissions: ['CHECKIN_WRITE'] }, 'CHECKIN_WRITE')).toBe(false)
  })
})
