import {
  Activity, ArrowRight, CalendarDays, ChevronRight, ClipboardList, CreditCard, Dumbbell, Package, ScanLine,
  ShoppingBag, UsersRound, Utensils, Wrench, type LucideIcon,
} from 'lucide-react'
import { useState, type FormEvent } from 'react'
import { Link, useOutletContext, useSearchParams } from 'react-router-dom'
import { FormField } from '../../components/FormField'
import { formText, PageHeader, ResourceNotice } from '../../components/Operations'
import { canManage, canOperate } from '../../routes/coreAccess'
import { displayDate, displayMoney, vietnamDate } from '../../services/clubTime'
import { queryPath, useResource } from '../../services/coreApi'
import type { UserSummary } from '../../services/auth'
import { Ranking, RevenueMix, TrendChart, revenueSeries, type MemberPoint, type RevenuePoint, type Source, type TopItem } from './ReportCharts'
import './reports.css'
import './dashboard.css'

type Dashboard = {
  totalMembers: number; activeMembers: number; expiredMembers: number; expiringMembers: number
  totalTrainers: number; totalClasses: number; revenueTodayVnd: string | null; revenueMonthVnd: string | null
  totalOrders: number; lowStockProducts: number | null; pendingFoodOrders: number | null; maintenanceDue: number
  revenue7Days: RevenuePoint[]; revenue12Months: RevenuePoint[]; revenueBreakdown: Source[]
  newMembers: MemberPoint[]; topProducts: TopItem[]; topFood: TopItem[]
}
type DateRange = { from: string; to: string }
type Metric = { label: string; value: string | number; icon: LucideIcon; href?: string; featured?: boolean }

const numberFormat = new Intl.NumberFormat('vi-VN')
const oldestDate = '1900-01-01'
const dayMs = 86_400_000
const rangeLimitDays = 1826

function rangeError(range: DateRange, today: string) {
  const datePattern = /^\d{4}-\d{2}-\d{2}$/
  if (!datePattern.test(range.from) || !datePattern.test(range.to)) return 'Chọn đủ ngày bắt đầu và ngày kết thúc.'
  const first = Date.parse(range.from)
  const last = Date.parse(range.to)
  if (!Number.isFinite(first) || !Number.isFinite(last) || new Date(first).toISOString().slice(0, 10) !== range.from
    || new Date(last).toISOString().slice(0, 10) !== range.to) return 'Ngày đã chọn không hợp lệ.'
  if (range.from > range.to) return 'Ngày kết thúc phải từ ngày bắt đầu trở đi.'
  if (range.from < oldestDate || range.to > today) return 'Chọn ngày từ năm 1900 đến hôm nay.'
  if (last - first > rangeLimitDays * dayMs) return 'Chọn kỳ phân tích tối đa 5 năm.'
  return ''
}

function isoDaysBefore(date: string, days: number) {
  return new Date(Date.parse(date) - days * dayMs).toISOString().slice(0, 10)
}

export function DashboardPage() {
  const profile = useOutletContext<UserSummary>()
  const [params, setParams] = useSearchParams()
  const today = vietnamDate()
  const currentMonth = { from: today.slice(0, 7) + '-01', to: today }
  const requested = { from: params.get('from') ?? '', to: params.get('to') ?? '' }
  const period = rangeError(requested, today) ? currentMonth : requested
  const isCurrent = period.from === currentMonth.from && period.to === currentMonth.to
  const overview = useResource<Dashboard>('/dashboard')
  const filtered = useResource<Dashboard>(isCurrent ? null : queryPath('/dashboard', period))
  const analysis = isCurrent ? overview : filtered
  const dashboard = overview.data
  const finances = Boolean(dashboard && canOperate(profile, 'PAYMENTS_CONFIRM') && dashboard.revenueTodayVnd !== null)

  function changePeriod(next: DateRange) {
    const copy = new URLSearchParams(params)
    copy.set('from', next.from)
    copy.set('to', next.to)
    setParams(copy, { preventScrollReset: true })
  }

  return (
    <div className="dashboard">
      <PageHeader title="Tổng quan vận hành" description={`Ngày ${displayDate(today)} · Giờ Việt Nam`}
        action={canManage(profile) && <Link className="button-secondary" to="/quan-tri/bao-cao">
          Xem báo cáo <ArrowRight size={16} aria-hidden="true" />
        </Link>} />
      {!dashboard && <ResourceNotice {...overview} />}
      {dashboard && <>
        <DashboardMetrics data={dashboard} finances={finances} />
        <div className={`dashboard-overview${finances ? ' dashboard-overview-finance' : ''}`}>
          {finances && <RevenueTrend data={dashboard} />}
          <OperationsPanel data={dashboard} profile={profile} finances={finances} />
        </div>
      </>}

      <section aria-labelledby="dashboard-period-title" className="dashboard-analysis">
        <PeriodFilter period={period} today={today} choose={changePeriod} />
        {(!isCurrent || Boolean(dashboard)) && <ResourceNotice {...analysis} />}
        {analysis.data && <div className={`dashboard-insights${finances ? ' dashboard-insights-finance' : ''}`}>
          <section className="panel dashboard-chart-panel">
            <h3>Hội viên mới theo tháng</h3>
            <TrendChart unit="count" points={analysis.data.newMembers.map((point) => ({
              period: point.period, value: point.newMembers,
            }))} label="Hội viên mới theo tháng" />
          </section>
          {finances && <>
            <section className="panel dashboard-chart-panel">
              <h3>Cơ cấu doanh thu</h3>
              <RevenueMix sources={analysis.data.revenueBreakdown} showTotal />
            </section>
            <Ranking title="Sản phẩm bán chạy" items={analysis.data.topProducts} headingLevel="h3" quantityLabel="sản phẩm" />
            <Ranking title="Món ăn được đặt nhiều" items={analysis.data.topFood} headingLevel="h3" quantityLabel="phần" />
          </>}
        </div>}
      </section>
    </div>
  )
}

function DashboardMetrics({ data, finances }: { data: Dashboard; finances: boolean }) {
  const metrics: Metric[] = [
    { label: 'Tổng hội viên', value: data.totalMembers, icon: UsersRound, href: '/quan-tri/hoi-vien' },
    { label: 'Hội viên đang hoạt động', value: data.activeMembers, icon: Activity },
    ...(finances ? [
      { label: 'Doanh thu hôm nay', value: displayMoney(data.revenueTodayVnd ?? '0'), icon: CreditCard, href: '/quan-tri/tai-chinh' },
      { label: 'Doanh thu tháng này', value: displayMoney(data.revenueMonthVnd ?? '0'), icon: CalendarDays, featured: true },
    ] : [
      { label: 'Lớp tập', value: data.totalClasses, icon: CalendarDays, href: '/lich-lop' },
      { label: 'Tổng đơn hàng', value: data.totalOrders, icon: ClipboardList },
    ]),
  ]
  return <dl className="dashboard-kpis" aria-label="Chỉ số vận hành hiện tại">
    {metrics.map(({ label, value, icon: Icon, href, featured }) => <div className="dashboard-kpi" data-featured={featured} key={label}>
      <dt>{href ? <Link to={href}>{label}<ChevronRight size={14} aria-hidden="true" /></Link> : label}</dt>
      <dd>{typeof value === 'number' ? numberFormat.format(value) : value}<span className="dashboard-kpi-icon" aria-hidden="true"><Icon size={18} /></span></dd>
    </div>)}
  </dl>
}

function RevenueTrend({ data }: { data: Dashboard }) {
  const [trend, setTrend] = useState<'weekly' | 'annual'>('weekly')
  const rows = trend === 'weekly' ? data.revenue7Days : data.revenue12Months
  const total = rows.reduce((sum, point) => sum + BigInt(point.totalVnd), 0n)
  return <section className="panel dashboard-chart-panel" aria-labelledby="dashboard-trend-title">
    <div className="dashboard-trend-heading">
      <div><h2 id="dashboard-trend-title">Doanh thu đã nhận</h2><p className="dashboard-chart-total">{displayMoney(total.toString())}</p></div>
      <div className="report-switch" role="group" aria-label="Khoảng thời gian doanh thu">
        <button type="button" aria-pressed={trend === 'weekly'} onClick={() => setTrend('weekly')}>7 ngày</button>
        <button type="button" aria-pressed={trend === 'annual'} onClick={() => setTrend('annual')}>12 tháng</button>
      </div>
    </div>
    <TrendChart points={revenueSeries(rows)} label={trend === 'weekly' ? 'Doanh thu 7 ngày gần nhất' : 'Doanh thu 12 tháng gần nhất'} />
  </section>
}

function OperationsPanel({ data, profile, finances }: { data: Dashboard; profile: UserSummary; finances: boolean }) {
  const alerts = [
    { label: 'Hội viên sắp hết hạn', value: data.expiringMembers, icon: CalendarDays, href: '/quan-tri/hoi-vien' },
    { label: 'Thiết bị đến hạn bảo trì', value: data.maintenanceDue, icon: Wrench, href: '/quan-tri/thiet-bi' },
    ...(data.lowStockProducts !== null && canOperate(profile, 'INVENTORY_WRITE')
      ? [{ label: 'Sản phẩm sắp hết hàng', value: data.lowStockProducts, icon: Package, href: '/quan-tri/kho' }] : []),
    ...(data.pendingFoodOrders !== null && canOperate(profile, 'FOOD_ORDERS_MANAGE')
      ? [{ label: 'Đơn món chờ xử lý', value: data.pendingFoodOrders, icon: Utensils, href: '/quan-tri/don-do-an' }] : []),
  ]
  const shortcuts = [
    ...(canOperate(profile, 'CHECKIN_WRITE') ? [{ label: 'Check-in', href: '/quan-tri/check-in', icon: ScanLine }] : []),
    ...(canOperate(profile, 'POS_WRITE') ? [{ label: 'Bán tại quầy', href: '/quan-tri/ban-hang', icon: ShoppingBag }] : []),
  ]
  return <section className="panel dashboard-ops" aria-labelledby="dashboard-ops-title">
    <h2 id="dashboard-ops-title">Việc cần xử lý</h2>
    <ul className="dashboard-alerts">
      {alerts.map(({ label, value, icon: Icon, href }) => <li key={label}>
        <Link to={href}><Icon size={17} aria-hidden="true" /><span>{label}</span>
          <strong data-positive={value > 0}>{numberFormat.format(value)}</strong>
          <ChevronRight size={14} aria-hidden="true" />
        </Link>
      </li>)}
    </ul>
    <dl className="dashboard-ops-counts" aria-label="Các chỉ số vận hành khác">
      <div><dt>Hội viên hết hạn</dt><dd>{numberFormat.format(data.expiredMembers)}</dd></div>
      <div><dt>{canManage(profile)
        ? <Link to="/quan-tri/huan-luyen-vien"><Dumbbell size={14} aria-hidden="true" /> Huấn luyện viên</Link>
        : 'Huấn luyện viên'}</dt><dd>{numberFormat.format(data.totalTrainers)}</dd></div>
      {finances && <>
        <div><dt><Link to="/lich-lop">Lớp tập</Link></dt><dd>{numberFormat.format(data.totalClasses)}</dd></div>
        <div><dt>Tổng đơn hàng</dt><dd>{numberFormat.format(data.totalOrders)}</dd></div>
      </>}
    </dl>
    {shortcuts.length > 0 && <nav className="dashboard-shortcuts" aria-label="Thao tác tại quầy">
      {shortcuts.map(({ label, href, icon: Icon }) => <Link key={href} className="button-secondary" to={href}>
        <Icon size={16} aria-hidden="true" />{label}
      </Link>)}
    </nav>}
  </section>
}

function PeriodFilter({ period, today, choose }: { period: DateRange; today: string; choose: (range: DateRange) => void }) {
  const [error, setError] = useState('')
  const options = [
    { label: 'Tháng này', range: { from: today.slice(0, 7) + '-01', to: today } },
    { label: '7 ngày qua', range: { from: isoDaysBefore(today, 6), to: today } },
    { label: '30 ngày qua', range: { from: isoDaysBefore(today, 29), to: today } },
  ]

  const selectedOption = options.findIndex(({ range }) => range.from === period.from && range.to === period.to)

  function apply(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const form = new FormData(event.currentTarget)
    const range = { from: formText(form, 'from'), to: formText(form, 'to') }
    const message = rangeError(range, today)
    setError(message)
    if (!message) choose(range)
  }

  return <div className="panel dashboard-period">
    <div className="dashboard-period-heading">
      <div><h2 id="dashboard-period-title">Phân tích theo kỳ</h2>
        <p>{displayDate(period.from)} – {displayDate(period.to)}</p>
      </div>
      <div className="report-switch dashboard-presets" role="group" aria-label="Kỳ phân tích nhanh">
        {options.map(({ label, range }, index) => <button key={label} type="button"
          aria-pressed={selectedOption === index}
          onClick={() => { setError(''); choose(range) }}>{label}</button>)}
      </div>
    </div>
    <form className="dashboard-date-fields" onSubmit={apply}>
      <FormField key={'from-' + period.from} name="from" type="date" label="Từ ngày" min={oldestDate} max={today} defaultValue={period.from} required />
      <FormField key={'to-' + period.to} name="to" type="date" label="Đến ngày" min={oldestDate} max={today} defaultValue={period.to} required />
      <button type="submit" className="button-primary">Áp dụng</button>
      {error && <p className="form-error" role="alert">{error}</p>}
    </form>
  </div>
}
