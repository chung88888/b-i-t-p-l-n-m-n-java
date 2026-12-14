import type { PropsWithChildren } from 'react'
import { Navigate, useOutletContext } from 'react-router-dom'
import type { UserSummary } from '../services/auth'
import { canManage, canOperate } from './coreAccess'

export type CoreAccess = 'operators' | 'member' | 'checkin' | 'management' | 'trainer' | 'pos' | 'food' | 'payments' | 'admin'

export function RequireCoreAccess({ access, children }: PropsWithChildren<{ access: CoreAccess }>) {
  const profile = useOutletContext<UserSummary>()
  const allowed = {
    operators: canManage(profile) || profile.roles.includes('STAFF'),
    member: profile.roles.includes('MEMBER') && Boolean(profile.memberId),
    checkin: canOperate(profile, 'CHECKIN_WRITE'),
    management: canManage(profile),
    admin: profile.roles.includes('ADMIN'),
    pos: canOperate(profile, 'POS_WRITE'),
    food: canOperate(profile, 'FOOD_ORDERS_MANAGE'),
    payments: canOperate(profile, 'PAYMENTS_CONFIRM'),
    trainer: profile.roles.includes('TRAINER') && Boolean(profile.trainerId),
  }[access]

  return allowed ? children : <Navigate to="/403" replace />
}
