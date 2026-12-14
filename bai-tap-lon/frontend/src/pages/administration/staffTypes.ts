import type { Role } from '../../services/auth'

export const roleLabels: Record<Role, string> = {
  ADMIN: 'Quản trị viên', MANAGER: 'Quản lý', STAFF: 'Nhân viên', TRAINER: 'Huấn luyện viên', MEMBER: 'Hội viên',
}

export const operationalRoles: Role[] = ['ADMIN', 'MANAGER', 'STAFF', 'TRAINER']
export const managedRoles: Role[] = ['STAFF', 'TRAINER']

export type StaffAccount = {
  id: string; fullName: string; email: string; roles: Role[]; isActive: boolean
}

export type Employee = {
  id: string; userId: string; code: string; fullName: string; email: string
  phone?: string | null; jobTitle?: string | null; hiredOn: string
  status: 'ACTIVE' | 'INACTIVE' | 'ARCHIVED'; roles: Role[]; accountActive: boolean
}
