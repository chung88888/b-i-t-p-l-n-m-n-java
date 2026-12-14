import { Outlet } from 'react-router-dom'
import clubImage from '../assets/club.jpg'
import { Brand } from '../components/Brand'

export function AuthLayout() {
  return (
    <main className="auth-layout">
      <aside className="auth-visual">
        <img className="auth-photo" src={clubImage} alt="" fetchPriority="high" />
        <div className="auth-brand"><Brand /></div>
        <div className="auth-caption">
          <div className="caption-accent" aria-hidden="true" />
          <p>Quản lý phòng tập.<br />Chủ động lịch tập.</p>
        </div>
      </aside>
      <div className="auth-content">
        <div className="mobile-brand"><Brand /></div>
        <div className="auth-form"><Outlet /></div>
      </div>
    </main>
  )
}
