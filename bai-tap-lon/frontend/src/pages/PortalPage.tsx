import { CircleUserRound, KeyRound } from 'lucide-react'
import { Link, Navigate, useOutletContext } from 'react-router-dom'
import { getPortalPath, hasPortalRole, type PortalPath } from '../routes/access'
import type { Role, UserSummary } from '../services/auth'

const portalNames = {
  '/quan-tri': 'Cổng vận hành',
  '/huan-luyen-vien': 'Cổng huấn luyện viên',
  '/hoi-vien': 'Cổng hội viên',
} satisfies Record<PortalPath, string>

const roleNames: Record<Role, string> = {
  ADMIN: 'Quản trị viên',
  MANAGER: 'Quản lý',
  STAFF: 'Nhân viên',
  TRAINER: 'Huấn luyện viên',
  MEMBER: 'Hội viên',
}

export function PortalPage({ portal }: { portal?: PortalPath }) {
  const profile = useOutletContext<UserSummary>()
  const currentPortal = portal ?? getPortalPath(profile.roles)
  if (currentPortal === '/403' || !hasPortalRole(currentPortal, profile.roles)) return <Navigate to="/403" replace />

  return (
    <>
      <header className="workspace-header">
        <p>{portalNames[currentPortal]}</p>
        <h1>Tài khoản của bạn</h1>
      </header>
      <section className="panel account-panel" aria-labelledby="profile-heading">
        <div className="panel-heading">
          <span className="panel-icon"><CircleUserRound size={24} aria-hidden="true" /></span>
          <h2 id="profile-heading">Thông tin tài khoản</h2>
        </div>
        <dl className="account-details">
          <div><dt>Họ và tên</dt><dd>{profile.fullName}</dd></div>
          <div><dt>Email</dt><dd>{profile.email}</dd></div>
          <div><dt>Vai trò</dt><dd>{profile.roles.map((role) => roleNames[role]).join(', ')}</dd></div>
        </dl>
        <Link to="/doi-mat-khau" className="button-secondary">
          <KeyRound size={17} aria-hidden="true" /> Đổi mật khẩu
        </Link>
      </section>
    </>
  )
}
