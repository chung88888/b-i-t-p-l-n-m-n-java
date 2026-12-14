import type { UserSummary } from '../services/auth'

type AccessProfile = Pick<UserSummary, 'roles' | 'permissions'>

export function canManage(profile: Pick<UserSummary, 'roles'>) {
  return profile.roles.includes('ADMIN') || profile.roles.includes('MANAGER')
}

export function canOperate(profile: AccessProfile, permission: string) {
  return canManage(profile) || (profile.roles.includes('STAFF') && profile.permissions.includes(permission))
}
