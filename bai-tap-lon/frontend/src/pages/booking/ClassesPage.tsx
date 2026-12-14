import { CalendarDays, Plus } from 'lucide-react'
import { useState, type FormEvent } from 'react'
import { Link, useNavigate, useOutletContext } from 'react-router-dom'
import { FormField } from '../../components/FormField'
import { formText, PageHeader, Pager, ResourceNotice, SelectField, Status } from '../../components/Operations'
import { canManage } from '../../routes/coreAccess'
import type { UserSummary } from '../../services/auth'
import { classTypes, type GroupClass } from '../../services/bookingTypes'
import { clubInputTime, formatClubTime, toClubInstant, vietnamDate } from '../../services/clubTime'
import { queryPath, useResource, type Page } from '../../services/coreApi'
import { ClassEditor } from './ClassEditor'
import { ClassWeek } from './ClassWeek'

export function ClassesPage() {
  const profile = useOutletContext<UserSummary>()
  const [own, setOwn] = useState(Boolean(profile.trainerId && !canManage(profile)))
  const [page, setPage] = useState(1)
  const [filters, setFilters] = useState({ type: '', from: '', to: '' })
  const [weekly, setWeekly] = useState(false)
  const [weekDate, setWeekDate] = useState(() => vietnamDate())
  const [editing, setEditing] = useState(false)
  const navigate = useNavigate()
  const trainerId = own ? profile.trainerId : null
  const result = useResource<Page<GroupClass>>(weekly ? null : queryPath('/classes', { page, ...filters, trainerId }), true)

  function apply(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const form = new FormData(event.currentTarget)
    const from = formText(form, 'from')
    const to = formText(form, 'to')
    setPage(1)
    setFilters((current) => ({
      type: formText(form, 'type'),
      from: weekly ? current.from : from ? toClubInstant(`${from}T00:00`) : '',
      to: weekly ? current.to : to ? toClubInstant(`${to}T23:59:59`) : '',
    }))
    setOwn(form.get('own') === 'on')
  }

  return (
    <>
      <PageHeader title="Lớp tập" description="Xem lịch Yoga, Gym nhóm, Zumba và Boxing theo giờ Việt Nam." action={canManage(profile) &&
        <button className="button-primary" type="button" onClick={() => setEditing(true)}><Plus size={17} /> Tạo lớp</button>} />
      <section className="panel operation-panel">
        <nav className="record-tabs" aria-label="Chế độ xem lịch lớp">
          <button type="button" aria-current={weekly ? undefined : 'page'} onClick={() => setWeekly(false)}>Danh sách</button>
          <button type="button" aria-current={weekly ? 'page' : undefined} onClick={() => setWeekly(true)}>Lịch tuần</button>
        </nav>
        <form className="filter-bar" onSubmit={apply}>
          <SelectField label="Loại lớp" name="type"><option value="">Tất cả loại lớp</option>{Object.entries(classTypes).map(([value, label]) => <option key={value} value={value}>{label}</option>)}</SelectField>
          {!weekly && <>
            <FormField label="Từ ngày" name="from" type="date" defaultValue={filters.from ? clubInputTime(filters.from).slice(0, 10) : ''} />
            <FormField label="Đến ngày" name="to" type="date" defaultValue={filters.to ? clubInputTime(filters.to).slice(0, 10) : ''} />
          </>}
          {profile.trainerId && <label className="checkbox-label mb-2"><input type="checkbox" name="own" defaultChecked={own} /> Lớp tôi phụ trách</label>}
          <button className="button-secondary" type="submit">Lọc lịch</button>
        </form>
        {weekly ? <ClassWeek key={`${filters.type}-${trainerId}`} type={filters.type} trainerId={trainerId} date={weekDate} onWeekChange={setWeekDate} /> : <>
          <ResourceNotice {...result} empty={result.data?.data.length === 0 ? 'Chưa có lớp trong khoảng đã chọn.' : undefined} />
          {result.data?.data.map((item) => <article className="schedule-row" key={item.id}>
            <div className="schedule-icon"><CalendarDays size={21} aria-hidden="true" /></div>
            <div><h2>{item.title}</h2><p>{classTypes[item.type] ?? item.type} · {formatClubTime(item.startAt)} · {item.roomName}</p><p>{item.trainerName} · {item.bookedCount}/{item.capacity} chỗ đã đặt</p></div>
            <div className="line-actions"><Status value={item.status} /><Link className="button-secondary" to={`/lich-lop/${item.id}`}>Xem lớp</Link></div>
          </article>)}
          {result.data && <Pager data={result.data} onPage={setPage} />}
        </>}
      </section>
      {editing && <ClassEditor close={() => setEditing(false)} saved={(item) => navigate(`/lich-lop/${item.id}`)} />}
    </>
  )
}
