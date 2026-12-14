import { ArrowLeft } from 'lucide-react'
import { Link } from 'react-router-dom'
import { Brand } from '../components/Brand'
import { useSession } from '../contexts/SessionContext'
import { getPortalPath } from '../routes/access'

export function RouteStatusPage({ forbidden = false }: { forbidden?: boolean }) {
  const { session } = useSession()
  const home = session ? getPortalPath(session.user.roles) : '/dang-nhap'
  const title = forbidden ? 'Bạn chưa có quyền truy cập' : 'Không tìm thấy trang'

  return (
    <main className="route-status">
      <div className="route-status-content">
        <Brand />
        <h1>{title}</h1>
        <p>{forbidden ? 'Tài khoản hiện tại không được cấp quyền vào khu vực này.' : 'Đường dẫn có thể đã thay đổi hoặc không còn tồn tại.'}</p>
        {home !== '/403' && (
          <Link to={home} className="button-primary">
            <ArrowLeft size={17} aria-hidden="true" /> {session ? 'Về tài khoản' : 'Về trang đăng nhập'}
          </Link>
        )}
      </div>
    </main>
  )
}
