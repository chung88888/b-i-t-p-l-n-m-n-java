import { ArrowLeft } from 'lucide-react'
import { useState, type FormEvent } from 'react'
import { Link, useOutletContext, useParams } from 'react-router-dom'
import { FormField } from '../../components/FormField'
import { Dialog, Feedback, formText, PageHeader, Pager, ResourceNotice, SelectField, Status } from '../../components/Operations'
import { useSession } from '../../contexts/SessionContext'
import { canManage } from '../../routes/coreAccess'
import type { UserSummary } from '../../services/auth'
import { classTypes, type Booking, type GroupClass } from '../../services/bookingTypes'
import { formatClubTime } from '../../services/clubTime'
import { mutate, queryPath, useResource, type Page } from '../../services/coreApi'
import type { Member } from '../../services/coreTypes'
import { useFormAction } from '../auth/useFormAction'
import { BookingAction } from './CheckBooking'
import { ClassEditor } from './ClassEditor'
import { useBookingClock } from './useBookingClock'

type BookingSelection = { item: Booking; operation: 'cancel' | 'attend' | 'noShow' }

export function ClassDetailsPage() {
  const { id } = useParams()
  if (!id) return null
  return <ClassDetails key={id} id={id} />
}

function ClassDetails({ id }: { id: string }) {
  const profile = useOutletContext<UserSummary>()
  const [page, setPage] = useState(1)
  const [dialog, setDialog] = useState<'enroll' | 'edit' | 'delete' | null>(null)
  const [selection, setSelection] = useState<BookingSelection>()
  const [success, setSuccess] = useState('')
  const result = useResource<GroupClass>(`/classes/${id}`)
  const item = result.data
  const ops = canManage(profile) || profile.roles.includes('STAFF')
  const assigned = Boolean(profile.trainerId && item?.trainerId === profile.trainerId)
  const bookings = useResource<Page<Booking>>((ops || assigned) && item ? queryPath(`/classes/${id}/bookings`, { page }) : null, true)
  const now = useBookingClock()

  function saved(message: string) {
    setDialog(null)
    setSelection(undefined)
    setSuccess(message)
    result.reload()
    bookings.reload()
  }

  return (
    <>
      <Link className="text-link back-link" to="/lich-lop"><ArrowLeft size={16} /> Danh sách lớp</Link>
      <PageHeader title={item?.title ?? 'Chi tiết lớp tập'} description={item && `${classTypes[item.type]} · ${item.trainerName} · ${item.roomName}`} action={item && <Status value={item.status} />} />
      <ResourceNotice {...result} />
      {item && <>
        <Feedback success={success} />
        <section className="panel operation-panel">
          <div className="section-heading"><h2>Thông tin lớp</h2><div className="line-actions">
            {canManage(profile) && item.status === 'SCHEDULED' && <>
              <button className="button-secondary" type="button" onClick={() => setDialog('edit')}>Sửa lớp</button>
              <button className="button-secondary danger-text" type="button" onClick={() => setDialog('delete')}>Hủy lớp</button>
            </>}
            {(ops || profile.memberId) && item.status === 'SCHEDULED' && Date.parse(item.startAt) > now && item.bookedCount < item.capacity &&
              <button className="button-primary" type="button" onClick={() => setDialog('enroll')}>Đăng ký lớp</button>}
          </div></div>
          <dl className="profile-details">
            <div><dt>Bắt đầu</dt><dd>{formatClubTime(item.startAt)}</dd></div>
            <div><dt>Kết thúc</dt><dd>{formatClubTime(item.endAt)}</dd></div>
            <div><dt>Chỗ đã đăng ký</dt><dd>{item.bookedCount}/{item.capacity}</dd></div>
          </dl>
        </section>
        {(ops || assigned) && <section className="panel operation-panel mt-5">
          <div className="section-heading"><h2>Hội viên đăng ký</h2></div>
          <ResourceNotice {...bookings} empty={bookings.data?.data.length === 0 ? 'Chưa có đăng ký.' : undefined} />
          {bookings.data?.data.map((booking) => <article className="membership-row" key={booking.id}>
            <strong>{booking.memberName}</strong>
            <div className="line-actions"><Status value={booking.status} />
              {booking.status === 'CONFIRMED' && <>
                {ops && Date.parse(booking.startAt) > now && <button className="button-secondary" type="button" onClick={() => setSelection({ item: booking, operation: 'cancel' })}>Hủy đăng ký</button>}
                {Date.parse(booking.startAt) <= now && <>
                  <button className="button-primary" type="button" onClick={() => setSelection({ item: booking, operation: 'attend' })}>Tham dự</button>
                  <button className="button-secondary" type="button" onClick={() => setSelection({ item: booking, operation: 'noShow' })}>Vắng mặt</button>
                </>}
              </>}
            </div>
          </article>)}
          {bookings.data && <Pager data={bookings.data} onPage={setPage} />}
        </section>}
        {dialog === 'edit' && <ClassEditor item={item} close={() => setDialog(null)} saved={() => saved('Đã cập nhật lớp tập.')} />}
        {dialog === 'delete' && <CancelClass item={item} close={() => setDialog(null)} saved={() => saved('Đã hủy lớp tập.')} />}
        {dialog === 'enroll' && <EnrollClass item={item} ops={ops} close={() => setDialog(null)} saved={() => saved('Đã đăng ký lớp tập.')} />}
        {selection && <BookingAction {...selection} kind="class" close={() => setSelection(undefined)} saved={() => saved('Đã cập nhật đăng ký lớp.')} />}
      </>}
    </>
  )
}

function EnrollClass({ item, ops, close, saved }: { item: GroupClass; ops: boolean; close: () => void; saved: () => void }) {
  const { session, setSession } = useSession()
  const action = useFormAction(() => setSession(null))
  const [search, setSearch] = useState('')
  const people = useResource<Page<Member>>(ops ? queryPath('/members', { q: search, status: 'ACTIVE', pageSize: 30 }) : null, true)

  function enroll(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (!session) return
    const memberId = formText(new FormData(event.currentTarget), 'memberId')
    void action.submit(async () => {
      await mutate(session.accessToken, `/classes/${item.id}/bookings`, 'POST', ops ? { memberId } : {})
      saved()
    })
  }

  return (
    <Dialog title="Đăng ký lớp tập" close={close}>
      <form className="form-stack" onSubmit={enroll}>
        <p><strong>{item.title}</strong> · {formatClubTime(item.startAt)}</p>
        <Feedback error={action.error} />
        {ops && <>
          <FormField label="Tìm hội viên" value={search} onChange={(event) => setSearch(event.target.value)} />
          <ResourceNotice {...people} />
          <SelectField label="Hội viên đăng ký" name="memberId" required><option value="">Chọn hội viên</option>
            {people.data?.data.map((person) => <option key={person.id} value={person.id}>{person.fullName} · {person.code}</option>)}
          </SelectField>
        </>}
        <button type="submit" className="button-primary justify-self-start" disabled={action.submitting}>Xác nhận đăng ký</button>
      </form>
    </Dialog>
  )
}

function CancelClass({ item, close, saved }: { item: GroupClass; close: () => void; saved: () => void }) {
  const { session, setSession } = useSession()
  const action = useFormAction(() => setSession(null))
  return <Dialog title="Hủy lớp tập" close={close}>
    <div className="form-stack">
      <p>Hủy lớp <strong>{item.title}</strong>?</p><Feedback error={action.error} />
      <button className="button-primary justify-self-start" type="button" disabled={action.submitting} onClick={() => {
        if (session) void action.submit(async () => { await mutate(session.accessToken, `/classes/${item.id}`, 'DELETE'); saved() })
      }}>Xác nhận hủy lớp</button>
    </div>
  </Dialog>
}
