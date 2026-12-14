import { ChevronLeft, ChevronRight } from 'lucide-react'
import { useState } from 'react'
import { Link } from 'react-router-dom'
import { Pager, ResourceNotice, Status } from '../../components/Operations'
import { classTypes, type GroupClass } from '../../services/bookingTypes'
import { clubInputTime, displayDate, vietnamDate } from '../../services/clubTime'
import { queryPath, useResource, type Page } from '../../services/coreApi'
import { classWeek, shiftClassDate } from './classWeekDates'
import './class-week.css'

const weekdays = ['Thứ Hai', 'Thứ Ba', 'Thứ Tư', 'Thứ Năm', 'Thứ Sáu', 'Thứ Bảy', 'Chủ nhật']

type ClassWeekProps = {
  type: string
  trainerId: string | null
  date: string
  onWeekChange: (date: string) => void
}

export function ClassWeek({ type, trainerId, date, onWeekChange }: ClassWeekProps) {
  const today = vietnamDate()
  const [page, setPage] = useState(1)
  const { days, from, to } = classWeek(date)
  const result = useResource<Page<GroupClass>>(queryPath('/classes', { page, from, to, type, trainerId }), true)

  function selectWeek(nextDate: string) {
    onWeekChange(nextDate)
    setPage(1)
  }

  const pageData = result.data

  return (
    <section aria-label="Lịch lớp theo tuần">
      <header className="class-week-header">
        <h2 aria-live="polite">Tuần {displayDate(days[0])} – {displayDate(days[6])}</h2>
        <nav className="class-week-actions" aria-label="Điều hướng tuần">
          <button className="button-secondary" type="button" onClick={() => selectWeek(shiftClassDate(date, -7))}><ChevronLeft size={16} aria-hidden="true" /> Tuần trước</button>
          <button className="button-secondary" type="button" onClick={() => selectWeek(today)} disabled={days.includes(today)}>Tuần này</button>
          <button className="button-secondary" type="button" onClick={() => selectWeek(shiftClassDate(date, 7))}>Tuần sau <ChevronRight size={16} aria-hidden="true" /></button>
        </nav>
      </header>
      <ResourceNotice {...result} empty={pageData?.pagination.totalItems === 0 ? 'Chưa có lớp trong tuần này.' : undefined} />
      {pageData && pageData.pagination.totalItems > 0 && days.map((day, index) => {
        const classes = pageData.data.filter((item) => vietnamDate(new Date(item.startAt)) === day)
        if (classes.length === 0) return null
        return <section className="class-week-day" key={day} aria-label={`${weekdays[index]} ${displayDate(day)}`}>
          <h3><time dateTime={day} aria-current={day === today ? 'date' : undefined}>{weekdays[index]}, {displayDate(day)}</time></h3>
          {classes.map((item) => <article className="class-week-entry" key={item.id}>
            <p className="class-week-time"><time dateTime={item.startAt}>{clubInputTime(item.startAt).slice(11)}</time> – <time dateTime={item.endAt}>{clubInputTime(item.endAt).slice(11)}</time></p>
            <div>
              <h4>{item.title}</h4>
              <p>{classTypes[item.type] ?? item.type} · {item.trainerName} · {item.roomName}</p>
              <p>{item.bookedCount}/{item.capacity} chỗ đã đặt</p>
            </div>
            <div className="class-week-actions"><Status value={item.status} /><Link className="button-secondary" to={`/lich-lop/${item.id}`}>Xem lớp</Link></div>
          </article>)}
        </section>
      })}
      {pageData && <Pager data={pageData} onPage={setPage} />}
    </section>
  )
}
