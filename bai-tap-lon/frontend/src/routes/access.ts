import type { Role } from '../services/auth'

export const PORTAL_ROLES = {
  '/quan-tri': ['ADMIN', 'MANAGER', 'STAFF'],
  '/huan-luyen-vien': ['TRAINER'],
  '/hoi-vien': ['MEMBER'],
} satisfies Record<string, Role[]>

export type PortalPath = keyof typeof PORTAL_ROLES

export function getPortalPath(roles: Role[]) {
  if (hasPortalRole('/quan-tri', roles)) return '/quan-tri'
  if (roles.includes('TRAINER')) return '/huan-luyen-vien'
  if (roles.includes('MEMBER')) return '/hoi-vien'
  return '/403'
}

export function hasPortalRole(portal: PortalPath, roles: Role[]) {
  const allowed: Role[] = PORTAL_ROLES[portal]
  return roles.some((role) => allowed.includes(role))
}

export function isSessionExpired(expiresAt: string, now = Date.now()) {
  const expiry = Date.parse(expiresAt)
  return !Number.isFinite(expiry) || expiry <= now
}

export function canManagePasswordResets(roles: Role[]) {
  return roles.includes('ADMIN') || roles.includes('MANAGER')
}
