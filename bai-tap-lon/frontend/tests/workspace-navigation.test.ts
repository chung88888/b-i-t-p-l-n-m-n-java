import { describe, expect, it } from 'vitest'
import { activeWorkspaceEntry, workspaceSections } from '../src/layouts/workspaceNavigation'
import type { UserSummary } from '../src/services/auth'

const profile = (roles: UserSummary['roles'], permissions: string[] = [], linked = false): UserSummary => ({
  id: '1', email: 'navigation@example.test', fullName: 'FITZONE', roles, permissions, memberId: linked ? '2' : null,
  trainerId: roles.includes('TRAINER') ? '3' : null,
})

describe('Điều hướng workspace theo vai trò', () => {
  it('ưu tiên tổng quan hội viên và loại các tác vụ quầy khỏi menu', () => {
    const entries = workspaceSections(profile(['MEMBER'], ['PAYMENTS_CONFIRM'], true)).flatMap((section) => section.items)
    expect(entries[0].to).toBe('/hoi-vien')
    expect(entries.map((entry) => entry.to)).toContain('/hoi-vien/thuc-don')
    expect(entries.some((entry) => entry.to.startsWith('/quan-tri'))).toBe(false)
  })

  it('giữ các thao tác của STAFF trong phạm vi cấp quyền', () => {
    const entries = workspaceSections(profile(['STAFF'], ['CHECKIN_WRITE'])).flatMap((section) => section.items)
    expect(entries[0].to).toBe('/quan-tri')
    expect(entries.map((entry) => entry.to)).toContain('/quan-tri/check-in')
    expect(entries.map((entry) => entry.to)).not.toContain('/quan-tri/tai-chinh')
    expect(entries.map((entry) => entry.to)).not.toContain('/quan-tri/bao-cao')
    expect(new Set(entries.map((entry) => entry.to)).size).toBe(entries.length)
  })

  it('xác định liên kết hiện tại cho bí danh và trang chi tiết', () => {
    const sections = workspaceSections(profile(['ADMIN']))
    expect(activeWorkspaceEntry(sections, '/quan-tri/tong-quan')?.label).toBe('Tổng quan')
    expect(activeWorkspaceEntry(sections, '/quan-tri/hoi-vien/15')?.label).toBe('Hội viên')
    expect(activeWorkspaceEntry(sections, '/quan-tri-khac')).toBeUndefined()
  })
})
