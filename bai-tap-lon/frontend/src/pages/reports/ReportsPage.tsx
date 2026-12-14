import { Download } from 'lucide-react'
import { useState, type FormEvent } from 'react'
import { FormField } from '../../components/FormField'
import { Feedback, formText, PageHeader, ResourceNotice, SelectField } from '../../components/Operations'
import { useSession } from '../../contexts/SessionContext'
import { api, bearer } from '../../services/auth'
import { displayMoney, vietnamDate } from '../../services/clubTime'
import { queryPath, useResource } from '../../services/coreApi'
import { useFormAction } from '../auth/useFormAction'
import { Ranking, RevenueMix, TrendChart, revenueSeries, type MemberPoint, type RevenuePoint, type Source, type TopItem } from './ReportCharts'
import './reports.css'

type Tab = 'revenue' | 'members' | 'items' | 'trainer'
type Revenue = { totalVnd: string; breakdown: Source[]; rows: RevenuePoint[] }
type Members = { rows: MemberPoint[]; renewedCount: number; eligibleCount: number; renewalRate: number; activeMembers: number; expiredMembers: number }
type Compensation = { trainerId: string; trainerName: string; completedSessions: number; completedClasses: number; baseSalaryVnd: string; commissionVnd: string; totalVnd: string }
const tabs: { id: Tab; label: string }[] = [
  { id: 'revenue', label: 'Doanh thu' }, { id: 'members', label: 'Hội viên' },
  { id: 'items', label: 'Xếp hạng' }, { id: 'trainer', label: 'Lương & hoa hồng PT' },
]

export function ReportsPage() {
  const [tab, setTab] = useState<Tab>('revenue')
  const [filter, setFilter] = useState(() => ({ from: `${vietnamDate().slice(0, 7)}-01`, to: vietnamDate(), groupBy: 'DAY' }))
  const { session, setSession } = useSession()
  const download = useFormAction(() => setSession(null))
  const { from, to, groupBy } = filter
  const revenue = useResource<Revenue>(tab === 'revenue' ? queryPath('/reports/revenue', filter) : null)
  const members = useResource<Members>(tab === 'members' ? queryPath('/reports/members', filter) : null)
  const products = useResource<TopItem[]>(tab === 'items' ? queryPath('/reports/top-items', { from, to, type: 'PRODUCT' }) : null)
  const food = useResource<TopItem[]>(tab === 'items' ? queryPath('/reports/top-items', { from, to, type: 'FOOD' }) : null)
  const trainers = useResource<Compensation[]>(tab === 'trainer' ? queryPath('/reports/trainer-compensation', { from, to }) : null)

  function apply(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const form = new FormData(event.currentTarget)
    setFilter({ from: formText(form, 'from'), to: formText(form, 'to'), groupBy: formText(form, 'groupBy') || groupBy })
  }

  function exportRevenue() {
    if (!session) return
    void download.submit(async () => {
      const file = await api.get<Blob>(queryPath('/reports/revenue/export', { ...filter, format: 'xlsx' }),
        { ...bearer(session.accessToken), responseType: 'blob' })
      const url = URL.createObjectURL(file.data)
      const link = document.createElement('a')
      link.href = url
      link.download = `fitzone-doanh-thu-${from}-${to}.xlsx`
      document.body.append(link)
      link.click()
      link.remove()
      window.setTimeout(() => URL.revokeObjectURL(url), 1000)
    })
  }

  return (
    <>
      <PageHeader title="Báo cáo" description="Đối chiếu số liệu thu, gia hạn và hoạt động theo kỳ."
        action={tab === 'revenue' && <button type="button" className="button-primary" onClick={exportRevenue} disabled={download.submitting || revenue.loading || !revenue.data}>
          <Download size={17} /> {download.submitting ? 'Đang tải Excel…' : 'Xuất Excel'}
        </button>} />
      <div className="report-stack">
        <Feedback error={download.error} />
        <section className="panel operation-panel">
          <nav className="record-tabs" aria-label="Loại báo cáo">
            {tabs.map((option) => <button key={option.id} type="button" aria-current={tab === option.id ? 'page' : undefined}
              onClick={() => setTab(option.id)}>{option.label}</button>)}
          </nav>
          <form className="filter-bar" onSubmit={apply}>
            <FormField name="from" label="Từ ngày" type="date" defaultValue={from} required />
            <FormField name="to" label="Đến ngày" type="date" defaultValue={to} required />
            {['revenue', 'members'].includes(tab) && <SelectField name="groupBy" label="Nhóm theo" defaultValue={groupBy}>
              <option value="DAY">Ngày</option><option value="MONTH">Tháng</option><option value="YEAR">Năm</option>
            </SelectField>}
            <button type="submit" className="button-secondary">Áp dụng</button>
          </form>
        </section>
        {tab === 'revenue' && <>
          <ResourceNotice {...revenue} />
          {revenue.data && <>
            <div className="report-columns">
              <section className="panel operation-panel"><div className="section-heading"><h2>Doanh thu theo kỳ</h2><strong>{displayMoney(revenue.data.totalVnd)}</strong></div>
                <TrendChart label="Doanh thu theo kỳ" points={revenueSeries(revenue.data.rows)} />
              </section>
              <section className="panel operation-panel"><div className="section-heading"><h2>Nguồn doanh thu</h2></div><RevenueMix sources={revenue.data.breakdown} /></section>
            </div>
            <section className="panel operation-panel"><div className="section-heading"><h2>Chi tiết doanh thu</h2></div>
              <div className="table-wrap"><table className="data-table"><thead><tr><th>Kỳ</th><th>Gói tập</th><th>PT</th><th>Bán lẻ</th><th>Đồ ăn</th><th>Tổng</th></tr></thead>
                <tbody>{revenue.data.rows.map((point) => <tr key={point.period}><td>{point.period}</td>
                  {[point.membershipVnd, point.ptVnd, point.retailVnd, point.foodVnd, point.totalVnd].map((amount, index) =>
                    <td key={index} className="report-money">{displayMoney(amount)}</td>)}</tr>)}</tbody>
              </table></div>
            </section>
          </>}
        </>}
        {tab === 'members' && <>
          <ResourceNotice {...members} />
          {members.data && <section className="panel operation-panel">
            <div className="section-heading"><h2>Hội viên theo kỳ</h2></div>
            <div className="report-member-summary">
              <p><strong>{members.data.activeMembers}</strong> hội viên hoạt động</p>
              <p><strong>{members.data.expiredMembers}</strong> hội viên hết hạn</p>
              <p><strong>{new Intl.NumberFormat('vi-VN', { maximumFractionDigits: 1 }).format(members.data.renewalRate)}%</strong> gia hạn
                <small>{members.data.renewedCount}/{members.data.eligibleCount} kỳ đủ điều kiện</small>
              </p>
            </div>
            <TrendChart label="Hội viên mới theo kỳ" unit="count"
              points={members.data.rows.map((entry) => ({ period: entry.period, value: entry.newMembers }))} />
          </section>}
        </>}
        {tab === 'items' && <div className="report-columns">
          <div><ResourceNotice {...products} />{products.data && <Ranking title="Sản phẩm bán chạy" items={products.data} />}</div>
          <div><ResourceNotice {...food} />{food.data && <Ranking title="Món ăn được đặt nhiều" items={food.data} />}</div>
        </div>}
        {tab === 'trainer' && <section className="panel operation-panel">
          <div className="section-heading"><h2>Tổng hợp lương và hoa hồng</h2></div>
          <p className="muted mb-4">Giá trị mô phỏng theo biểu lương có hiệu lực và buổi PT đã hoàn thành.</p>
          <ResourceNotice {...trainers} empty={trainers.data?.length === 0 ? 'Chưa có dữ liệu huấn luyện viên.' : undefined} />
          {trainers.data && trainers.data.length > 0 && <div className="table-wrap"><table className="data-table">
            <thead><tr><th>Huấn luyện viên</th><th>Ca lớp</th><th>Buổi PT</th><th>Lương cơ bản</th><th>Hoa hồng</th><th>Tổng</th></tr></thead>
            <tbody>{trainers.data.map((trainer) => <tr key={trainer.trainerId}><td>{trainer.trainerName}</td>
              <td>{trainer.completedClasses}</td><td>{trainer.completedSessions}</td><td className="report-money">{displayMoney(trainer.baseSalaryVnd)}</td>
              <td className="report-money">{displayMoney(trainer.commissionVnd)}</td><td className="report-money">{displayMoney(trainer.totalVnd)}</td></tr>)}</tbody>
          </table></div>}
        </section>}
      </div>
    </>
  )
}
