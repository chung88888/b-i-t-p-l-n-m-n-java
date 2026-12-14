import { describe, expect, it } from 'vitest'
import { workspaceSections } from '../src/layouts/workspaceNavigation'
import type { UserSummary } from '../src/services/auth'
import { validateClubHours } from '../src/pages/administration/settingsHours'

function menuFor(role: UserSummary['roles'][number]) {
  return workspaceSections({
    id: '1', email: 'admin-test@example.test', fullName: 'FITZONE', roles: [role],
    permissions: [], memberId: null, trainerId: null,
  }).flatMap((section) => section.items.map((item) => item.to))
}

describe('Quyền giao diện quản trị', () => {
  it('chỉ đưa Nhân viên vào menu ADMIN/MANAGER và Cài đặt vào menu ADMIN', () => {
    expect(menuFor('ADMIN')).toContain('/quan-tri/nhan-vien')
    expect(menuFor('MANAGER')).toContain('/quan-tri/nhan-vien')
    expect(menuFor('ADMIN')).toContain('/quan-tri/cai-dat')
    expect(menuFor('MANAGER')).not.toContain('/quan-tri/cai-dat')
    expect(menuFor('STAFF')).not.toContain('/quan-tri/nhan-vien')
    expect(menuFor('MEMBER')).not.toContain('/quan-tri/cai-dat')
  })
})

describe('Khung giờ phòng tập', () => {
  it('cho phép nhiều ca liền kề trong ngày và kết thúc tại 24:00', () => {
    expect(validateClubHours([
      { weekday: 3, opensAt: '12:00', closesAt: '24:00' },
      { weekday: 3, opensAt: '06:00', closesAt: '12:00' },
    ])).toBeUndefined()
  })

  it('từ chối giờ giao nhau, ca qua nửa đêm và giờ không hợp lệ', () => {
    expect(validateClubHours([
      { weekday: 3, opensAt: '09:00', closesAt: '12:30' },
      { weekday: 3, opensAt: '12:00', closesAt: '24:00' },
    ])).toMatch(/giao nhau/i)
    expect(validateClubHours([{ weekday: 3, opensAt: '21:00', closesAt: '02:00' }])).toMatch(/trước/i)
    expect(validateClubHours([{ weekday: 3, opensAt: '24:01', closesAt: '24:00' }])).toMatch(/hợp lệ/i)
  })
})
