import { useState, type FormEvent } from 'react'
import { useOutletContext } from 'react-router-dom'
import { FormField } from '../../components/FormField'
import { Dialog, Feedback, formText, PageHeader, ResourceNotice, SelectField } from '../../components/Operations'
import { useSession } from '../../contexts/SessionContext'
import { canManage } from '../../routes/coreAccess'
import type { UserSummary } from '../../services/auth'
import { ptSessionChoices } from '../../services/bookingSlots'
import type { Room, TimeSlot, Trainer } from '../../services/bookingTypes'
import { formatClubTime, toClubInstant, vietnamDate } from '../../services/clubTime'
import { mutate, queryPath, useResource, type Page } from '../../services/coreApi'
import type { Member } from '../../services/coreTypes'
import { useFormAction } from '../auth/useFormAction'
import { BookingHistory } from './BookingHistory'

type Search = { trainerId: string; from: string; to: string; durationMinutes: number }

export function PtPage() {
  const profile = useOutletContext<UserSummary>()
  const ops = canManage(profile) || profile.roles.includes('STAFF')
  const mayBook = ops || Boolean(profile.memberId)
  const [search, setSearch] = useState<Search>()
  const [chosen, setChosen] = useState<TimeSlot>()
  const [success, setSuccess] = useState('')
  const [revision, setRevision] = useState(0)
  const trainers = useResource<Page<Trainer>>(mayBook ? '/trainers?pageSize=100' : null, true)
  const slots = useResource<TimeSlot[]>(search ? queryPath(`/trainers/${search.trainerId}/availability`, search) : null)
  const choices = slots.data && search ? ptSessionChoices(slots.data, search.durationMinutes) : []

  function find(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const form = new FormData(event.currentTarget)
    setSearch({
      trainerId: formText(form, 'trainerId'),
      from: toClubInstant(formText(form, 'from')),
      to: toClubInstant(formText(form, 'to')),
      durationMinutes: Number(form.get('durationMinutes')),
    })
  }

  return (
    <>
      <PageHeader title="Lịch PT cá nhân" description={mayBook ? 'Tìm giờ trống của huấn luyện viên và đặt buổi tập.' : 'Xem lịch PT được phân công và xác nhận kết quả tập.'} />
      <Feedback success={success} />
      {mayBook && <section className="panel operation-panel mb-5">
        <div className="section-heading"><h2>Tìm khung giờ trống</h2></div>
        <ResourceNotice {...trainers} />
        <form className="filter-bar" onSubmit={find}>
          <SelectField label="Huấn luyện viên" name="trainerId" required><option value="">Chọn huấn luyện viên</option>
            {trainers.data?.data.filter((trainer) => trainer.isActive).map((trainer) => <option key={trainer.id} value={trainer.id}>{trainer.fullName}</option>)}
          </SelectField>
          <FormField label="Từ (giờ Việt Nam)" name="from" type="datetime-local" required defaultValue={`${vietnamDate()}T00:00`} />
          <FormField label="Đến (giờ Việt Nam)" name="to" type="datetime-local" required defaultValue={`${vietnamDate(new Date(Date.now() + 7 * 86_400_000))}T23:59`} />
          <FormField label="Thời lượng (phút)" name="durationMinutes" type="number" required defaultValue={60} min={1} max={720} />
          <button className="button-secondary" type="submit">Tìm lịch</button>
        </form>
        <ResourceNotice {...slots} empty={slots.data && choices.length === 0 ? 'Không có khung giờ phù hợp.' : undefined} />
        {choices.length > 0 && <div className="slot-grid">
          {choices.map((slot) => <button key={slot.startAt} className="button-secondary" type="button" onClick={() => setChosen(slot)}>
            {formatClubTime(slot.startAt)} – {formatClubTime(slot.endAt)}
          </button>)}
        </div>}
      </section>}
      <BookingHistory key={revision} path="/pt-sessions" trainer={ops || Boolean(profile.trainerId)} />
      {chosen && search && <ReservePt slot={chosen} trainerId={search.trainerId} ops={ops} close={() => setChosen(undefined)} saved={() => {
        setChosen(undefined)
        setSuccess('Đã đặt lịch PT.')
        slots.reload()
        setRevision((current) => current + 1)
      }} />}
    </>
  )
}

function ReservePt({ slot, trainerId, ops, close, saved }: { slot: TimeSlot; trainerId: string; ops: boolean; close: () => void; saved: () => void }) {
  const { session, setSession } = useSession()
  const action = useFormAction(() => setSession(null))
  const [search, setSearch] = useState('')
  const rooms = useResource<Page<Room>>('/rooms?pageSize=100', true)
  const people = useResource<Page<Member>>(ops ? queryPath('/members', { q: search, status: 'ACTIVE', pageSize: 30 }) : null, true)

  function reserve(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (!session) return
    const form = new FormData(event.currentTarget)
    const roomId = formText(form, 'roomId') || null
    const body = { trainerId, roomId, ...slot, ...(ops ? { memberId: formText(form, 'memberId') } : {}) }
    void action.submit(async () => {
      await mutate(session.accessToken, '/pt-sessions', 'POST', body)
      saved()
    })
  }

  return (
    <Dialog title="Đặt buổi PT" close={close}>
      <form className="form-stack" onSubmit={reserve}>
        <p>{formatClubTime(slot.startAt)} – {formatClubTime(slot.endAt)}</p>
        <Feedback error={action.error} />
        {ops && <>
          <FormField label="Tìm hội viên" value={search} onChange={(event) => setSearch(event.target.value)} />
          <ResourceNotice {...people} />
          <SelectField label="Hội viên" name="memberId" required><option value="">Chọn hội viên</option>{people.data?.data.map((person) => <option key={person.id} value={person.id}>{person.fullName} · {person.code}</option>)}</SelectField>
        </>}
        <ResourceNotice {...rooms} />
        <SelectField label="Phòng tập (tùy chọn)" name="roomId"><option value="">Không chỉ định</option>{rooms.data?.data.filter((room) => room.isActive).map((room) => <option key={room.id} value={room.id}>{room.name}</option>)}</SelectField>
        <button className="button-primary justify-self-start" type="submit" disabled={action.submitting}>Xác nhận đặt PT</button>
      </form>
    </Dialog>
  )
}
