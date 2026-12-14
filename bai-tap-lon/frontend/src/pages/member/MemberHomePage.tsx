import { ArrowRight, Bell, CalendarDays, ChevronRight, Dumbbell, QrCode, Receipt, Salad, ScanLine, Ticket, Timer } from 'lucide-react'
import { Link, useOutletContext } from 'react-router-dom'
import clubImage from '../../assets/club.jpg'
import { ResourceNotice, Status } from '../../components/Operations'
import type { UserSummary } from '../../services/auth'
import { displayDate, displayMoney, formatClubTime } from '../../services/clubTime'
import { useResource } from '../../services/coreApi'
import './MemberHomePage.css'

type Membership = {
  id: string
  planName: string
  status: 'ACTIVE' | 'FROZEN' | 'SCHEDULED' | 'PENDING_PAYMENT'
  startsOn: string
  endsOnExclusive: string
  remainingPtSessions: number | null
  reservedPtSessions: number
}

type Booking = {
  id: string
  classId: string | null
  kind: 'CLASS' | 'PT'
  title: string
  trainerName: string
  roomName: string | null
  startAt: string
}

type Overview = {
  memberId: string
  memberCode: string
  fullName: string
  memberships: Membership[]
  upcomingBookings: Booking[]
  recentFoodOrder: { id: string; code: string; status: string; pickupAt: string } | null
  lastCheckinAt: string | null
  checkinsThisMonth: number
  unreadNotifications: number
  outstandingVnd: string
}

const quickLinks = [
  { to: '/lich-lop', label: 'Tìm lớp tập', icon: CalendarDays },
  { to: '/lich-pt', label: 'Đặt lịch PT', icon: Dumbbell },
  { to: '/hoi-vien/thuc-don', label: 'Xem thực đơn', icon: Salad },
]

const dateNumber = new Intl.DateTimeFormat('vi-VN', { timeZone: 'Asia/Ho_Chi_Minh', day: '2-digit' })
const monthNumber = new Intl.DateTimeFormat('vi-VN', { timeZone: 'Asia/Ho_Chi_Minh', month: '2-digit' })

export function MemberHomePage() {
  const profile = useOutletContext<UserSummary>()
  const overview = useResource<Overview>('/dashboard/member')
  const data = overview.data

  return (
    <div className="member-home">
      <header className="member-hero">
        <img src={clubImage} alt="" className="member-hero-image" />
        <div className="member-hero-content">
          <p className="member-hero-kicker">{data ? `Mã hội viên · ${data.memberCode}` : 'Cổng hội viên FITZONE'}</p>
          <h1>Chào {data?.fullName ?? profile.fullName}</h1>
          <p>Theo dõi lịch tập, gói đang sử dụng và đơn đồ ăn của bạn.</p>
          <div className="line-actions member-hero-actions">
            <Link to="/hoi-vien/check-in" className="button-primary"><QrCode size={18} aria-hidden="true" /> Check-in</Link>
            <Link to="/hoi-vien/lich-cua-toi" className="button-secondary">Lịch của tôi <ArrowRight size={17} aria-hidden="true" /></Link>
          </div>
        </div>
      </header>

      <nav className="member-shortcuts" aria-label="Thao tác nhanh">
        {quickLinks.map(({ to, label, icon: Icon }) => (
          <Link key={to} to={to} className="member-shortcut">
            <span className="member-icon"><Icon size={19} aria-hidden="true" /></span>
            <strong>{label}</strong>
            <ChevronRight size={17} aria-hidden="true" />
          </Link>
        ))}
      </nav>

      <ResourceNotice {...overview} />
      {data && <>
        <section className="member-home-metrics" aria-label="Hoạt động và khoản phải thanh toán">
          <Metric icon={ScanLine} label="Check-in tháng này" value={String(data.checkinsThisMonth)}
            detail={data.lastCheckinAt ? `Lần gần nhất ${formatClubTime(data.lastCheckinAt)}` : 'Chưa check-in'}
            href="/hoi-vien/ho-so?tab=checkin" />
          <Metric icon={Bell} label="Thông báo chưa đọc" value={String(data.unreadNotifications)}
            detail="Mở hộp thông báo" href="/thong-bao" />
          <Metric icon={Receipt} label="Còn phải thanh toán" value={displayMoney(data.outstandingVnd)}
            detail={data.outstandingVnd === '0' ? 'Không có số dư cần thanh toán' : 'Thanh toán tại quầy'} />
        </section>

        <div className="member-content-grid">
          <section className="panel member-panel" aria-labelledby="member-schedule-title">
            <div className="member-panel-heading">
              <div className="member-panel-title"><CalendarDays size={21} aria-hidden="true" /><h2 id="member-schedule-title">Lịch sắp tới</h2></div>
              <Link to="/hoi-vien/lich-cua-toi" className="member-panel-link">Xem lịch <ArrowRight size={15} aria-hidden="true" /></Link>
            </div>
            {data.upcomingBookings.length ? (
              <ul className="member-records">
                {data.upcomingBookings.map((booking) => <BookingRow key={`${booking.kind}-${booking.id}`} booking={booking} />)}
              </ul>
            ) : <EmptyPanel icon={CalendarDays} text="Bạn chưa có buổi tập sắp tới." to="/lich-lop" action="Tìm lớp phù hợp" />}
          </section>

          <section className="panel member-panel" aria-labelledby="member-plans-title">
            <div className="member-panel-heading">
              <div className="member-panel-title"><Ticket size={21} aria-hidden="true" /><h2 id="member-plans-title">Gói tập của bạn</h2></div>
              <Link to="/hoi-vien/ho-so?tab=goi-tap" className="member-panel-link">Chi tiết <ArrowRight size={15} aria-hidden="true" /></Link>
            </div>
            {data.memberships.length ? (
              <ul className="member-records">
                {data.memberships.map((plan) => <MembershipRow key={plan.id} plan={plan} />)}
              </ul>
            ) : <EmptyPanel icon={Ticket} text="Bạn chưa có gói tập hiện hành." to="/goi-tap" action="Xem các gói tập" />}
          </section>
        </div>

        <section className="panel member-panel member-food-panel" aria-labelledby="member-food-title">
          <div className="member-panel-heading">
            <div className="member-panel-title"><Salad size={21} aria-hidden="true" /><h2 id="member-food-title">Đơn đồ ăn gần nhất</h2></div>
            <Link to="/hoi-vien/don-do-an" className="member-panel-link">Xem đơn <ArrowRight size={15} aria-hidden="true" /></Link>
          </div>
          {data.recentFoodOrder ? (
            <div className="member-food-summary">
              <div>
                <strong className="mono">{data.recentFoodOrder.code}</strong>
                <p className="member-support">Nhận món {formatClubTime(data.recentFoodOrder.pickupAt)}</p>
              </div>
              <Status value={data.recentFoodOrder.status} />
            </div>
          ) : <EmptyPanel icon={Salad} text="Bạn chưa đặt món." to="/hoi-vien/thuc-don" action="Khám phá thực đơn" />}
        </section>
      </>}
    </div>
  )
}

function Metric({ icon: Icon, label, value, detail, href }: {
  icon: typeof Bell; label: string; value: string; detail: string; href?: string
}) {
  const body = <>
    <span className="member-icon"><Icon size={18} aria-hidden="true" /></span>
    <div className="member-metric-text">
      <p>{label}</p>
      <strong>{value}</strong>
      <small>{detail}{href && <ArrowRight size={13} aria-hidden="true" />}</small>
    </div>
  </>
  return href
    ? <Link to={href} className="panel member-metric">{body}</Link>
    : <div className="panel member-metric">{body}</div>
}

function BookingRow({ booking }: { booking: Booking }) {
  const date = new Date(booking.startAt)
  return (
    <li className="member-booking-row">
      <div className="member-calendar-tile" aria-hidden="true">
        <strong>{dateNumber.format(date)}</strong>
        <span>Th. {monthNumber.format(date)}</span>
      </div>
      <div className="member-record-copy">
        <Link className="text-link" to={booking.classId ? `/lich-lop/${booking.classId}` : '/hoi-vien/lich-cua-toi'}>{booking.title}</Link>
        <p>{booking.trainerName}{booking.roomName ? ` · ${booking.roomName}` : ''}</p>
        <time dateTime={booking.startAt}><Timer size={14} aria-hidden="true" /> {formatClubTime(booking.startAt)}</time>
      </div>
    </li>
  )
}

function MembershipRow({ plan }: { plan: Membership }) {
  return (
    <li className="member-plan-row">
      <div className="member-record-copy">
        <h3>{plan.planName}</h3>
        <p>{displayDate(plan.startsOn)} đến trước {displayDate(plan.endsOnExclusive)}</p>
        {plan.remainingPtSessions !== null && <p>{plan.remainingPtSessions} buổi PT chưa dùng · {plan.reservedPtSessions} đã đặt</p>}
      </div>
      {plan.status === 'SCHEDULED'
        ? <span className="status-pill" data-status="SCHEDULED">Sắp hiệu lực</span>
        : <Status value={plan.status} />}
    </li>
  )
}

function EmptyPanel({ icon: Icon, text, to, action }: { icon: typeof Bell; text: string; to: string; action: string }) {
  return (
    <div className="member-empty">
      <span className="member-icon"><Icon size={19} aria-hidden="true" /></span>
      <p>{text}</p>
      <Link to={to} className="member-panel-link">{action} <ArrowRight size={15} aria-hidden="true" /></Link>
    </div>
  )
}
