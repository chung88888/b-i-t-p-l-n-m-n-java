import { ChartNoAxesColumn } from 'lucide-react'
import { useEffect, useRef, useState } from 'react'
import { Area, AreaChart, Bar, BarChart, CartesianGrid, Tooltip, XAxis, YAxis } from 'recharts'
import { displayMoney } from '../../services/clubTime'
import { sourceNames } from './revenueSources'

export type RevenuePoint = {
  period: string
  totalVnd: string
  membershipVnd: string
  ptVnd: string
  retailVnd: string
  foodVnd: string
}
export type Source = { type: string; totalVnd: string }
export type TopItem = { id: string; name: string; quantity: number; totalVnd: string }
export type MemberPoint = { period: string; newMembers: number }
type ChartPoint = { period: string; value: number; exact?: string }
type ChartUnit = 'money' | 'count'

const sourceColors: Record<string, string> = { MEMBERSHIP: '#1d4ed8', PT: '#3ea5e5', RETAIL: '#e77829', FOOD: '#4c826d' }
const compact = new Intl.NumberFormat('vi-VN', { notation: 'compact', maximumFractionDigits: 1 })
const numberFormat = new Intl.NumberFormat('vi-VN', { maximumFractionDigits: 1 })

function periodLabel(period: string, short = false) {
  const [year, month, day] = period.split('-')
  if (day) return short ? `${day}/${month}` : `${day}/${month}/${year}`
  if (month) return short ? `T${Number(month)}/${year.slice(2)}` : `Tháng ${Number(month)}/${year}`
  return period
}

function ChartEmpty({ children }: { children: string }) {
  return <p className="report-chart-empty"><ChartNoAxesColumn size={20} aria-hidden="true" />{children}</p>
}

function ChartPlot({ points, unit, label }: { points: ChartPoint[]; unit: ChartUnit; label: string }) {
  const element = useRef<HTMLDivElement>(null)
  const [width, setWidth] = useState(0)
  useEffect(() => {
    const chart = element.current
    if (!chart) return
    const observer = new ResizeObserver(([event]) => setWidth(Math.floor(event.contentRect.width)))
    observer.observe(chart)
    return () => observer.disconnect()
  }, [])

  const chartHeight = unit === 'money' ? 244 : 206
  const plot = {
    data: points, width, height: chartHeight, margin: { top: 12, right: 12, bottom: 4, left: 0 },
    accessibilityLayer: true,
  }
  const grid = <CartesianGrid stroke="#e7edf5" vertical={false} strokeDasharray="4 4" />
  const x = <XAxis dataKey="period" stroke="#53627a" fontSize={11} tickLine={false} axisLine={false}
    tickFormatter={(period: string) => periodLabel(period, true)} minTickGap={14} />

  return <div ref={element} className="report-chart" data-unit={unit} role="group" aria-label={label}>
    {width > 0 && (unit === 'money' ? <AreaChart {...plot}>
      {grid}{x}
      <YAxis width={46} stroke="#53627a" fontSize={11} tickLine={false} axisLine={false}
        tickFormatter={(value: number) => compact.format(value)} />
      <Tooltip labelFormatter={(period) => periodLabel(String(period))}
        formatter={(value, _, item) => [displayMoney(item.payload.exact ?? String(value)), 'Doanh thu']} />
      <Area dataKey="value" type="linear" fill="#dbeafe" stroke="#1d4ed8" strokeWidth={2.4}
        dot={points.length === 1 ? { r: 4 } : false} activeDot={{ r: 4 }} isAnimationActive={false} />
    </AreaChart> : <BarChart {...plot}>
      {grid}{x}
      <YAxis width={36} stroke="#53627a" fontSize={11} tickLine={false} axisLine={false}
        allowDecimals={false} tickFormatter={(value: number) => compact.format(value)} />
      <Tooltip labelFormatter={(period) => periodLabel(String(period))}
        formatter={(value) => [numberFormat.format(Number(value)), 'Hội viên mới']} />
      <Bar dataKey="value" fill="#287479" radius={[4, 4, 0, 0]} maxBarSize={44} isAnimationActive={false} />
    </BarChart>)}
  </div>
}

export function TrendChart({ points, unit = 'money', label }: { points: ChartPoint[]; unit?: ChartUnit; label: string }) {
  if (!points.length || points.every((point) => point.value === 0)) {
    return <ChartEmpty>{unit === 'money' ? 'Chưa ghi nhận doanh thu trong khoảng này.' : 'Chưa có hội viên mới trong kỳ.'}</ChartEmpty>
  }
  return <>
    <ChartPlot points={points} unit={unit} label={label} />
    <details className="report-chart-data">
      <summary>Xem dữ liệu biểu đồ</summary>
      <table aria-label={label}>
        <thead><tr><th scope="col">Kỳ</th><th scope="col">{unit === 'money' ? 'Doanh thu' : 'Hội viên mới'}</th></tr></thead>
        <tbody>{points.map((point) => <tr key={point.period}><th scope="row">{periodLabel(point.period)}</th>
          <td>{unit === 'money' ? displayMoney(point.exact ?? point.value) : numberFormat.format(point.value)}</td></tr>)}</tbody>
      </table>
    </details>
  </>
}

export function revenueSeries(rows: RevenuePoint[]) {
  return rows.map((point) => ({ period: point.period, value: Number(point.totalVnd), exact: point.totalVnd }))
}

export function RevenueMix({ sources, showTotal = false }: { sources: Source[]; showTotal?: boolean }) {
  const total = sources.reduce((sum, source) => sum + BigInt(source.totalVnd), 0n)
  if (total === 0n) return <ChartEmpty>Chưa có doanh thu đã nhận trong kỳ.</ChartEmpty>
  return (
    <div>
      {showTotal && <p className="dashboard-chart-total">{displayMoney(total.toString())}</p>}
      <div className="report-mix" aria-hidden="true">
        {sources.filter((source) => BigInt(source.totalVnd) > 0n).map((source) => (
          <span key={source.type} style={{
            backgroundColor: sourceColors[source.type] ?? '#64748b',
            flexGrow: Number(BigInt(source.totalVnd) * 10000n / total) || 1,
          }} />
        ))}
      </div>
      <ul className="report-rank report-mix-list" aria-label="Tỷ trọng doanh thu theo nguồn">
        {sources.map((source) => {
          const proportion = Number(BigInt(source.totalVnd) * 1000n / total) / 10
          return <li key={source.type}>
            <span className="report-dot" style={{ backgroundColor: sourceColors[source.type] ?? '#64748b' }} aria-hidden="true" />
            <span>{sourceNames[source.type] ?? source.type}<small>{numberFormat.format(proportion)}%</small></span>
            <strong>{displayMoney(source.totalVnd)}</strong>
          </li>
        })}
      </ul>
    </div>
  )
}

export function Ranking({ items, title, headingLevel: Heading = 'h2', quantityLabel = 'lượt bán' }: {
  items: TopItem[]; title: string; headingLevel?: 'h2' | 'h3'; quantityLabel?: string
}) {
  return (
    <section className="panel operation-panel">
      <div className="section-heading"><Heading>{title}</Heading></div>
      {!items.length ? <ChartEmpty>Chưa có mặt hàng đã thanh toán trong kỳ.</ChartEmpty> :
        <ol className="report-rank" aria-label={title}>
          {items.map((item, index) => <li key={item.id}>
            <span className="report-rank-position" aria-hidden="true">{index + 1}</span>
            <span>{item.name}<small>{numberFormat.format(item.quantity)} {quantityLabel}</small></span>
            <strong>{displayMoney(item.totalVnd)}</strong>
          </li>)}
        </ol>}
    </section>
  )
}
