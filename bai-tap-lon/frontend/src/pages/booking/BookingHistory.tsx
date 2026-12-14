import { useState } from 'react'
import { Link, useOutletContext } from 'react-router-dom'
import { Feedback, PageHeader, Pager, ResourceNotice, Status } from '../../components/Operations'
import type { UserSummary } from '../../services/auth'
import { type Booking } from '../../services/bookingTypes'
import { formatClubTime } from '../../services/clubTime'
import { queryPath, useResource, type Page } from '../../services/coreApi'
import { BookingAction } from './CheckBooking'
import { useBookingClock } from './useBookingClock'

export function MyBookingsPage() {
  const profile = useOutletContext<UserSummary>()
  return <>
    <PageHeader title="Lịch tập của tôi" description="Xem lớp nhóm, buổi PT và hủy lịch sắp tới." />
    {profile.memberId && <BookingHistory path={`/members/${profile.memberId}/bookings`} />}
  </>
}

export function BookingHistory({ path, trainer = false }: { path: string; trainer?: boolean }) {
  const [page, setPage] = useState(1)
  const [selection, setSelection] = useState<{ item: Booking; operation: 'cancel' | 'attend' | 'noShow' }>()
  const [success, setSuccess] = useState('')
  const result = useResource<Page<Booking>>(queryPath(path, { page }), true)
  const now = useBookingClock()

  return (
    <section className="panel operation-panel">
      <div className="section-heading"><h2>{trainer ? 'Buổi PT đã đặt' : 'Lịch đã đăng ký'}</h2></div>
      <Feedback success={success} />
      <ResourceNotice {...result} empty={result.data?.data.length === 0 ? 'Chưa có lịch đăng ký.' : undefined} />
      {result.data?.data.map((item) => {
        const upcoming = Date.parse(item.startAt) > now
        return <article className="membership-row" key={`${item.classId ? 'class' : 'pt'}-${item.id}`}>
          <div>
            <h3>{item.classId ? <Link className="text-link" to={`/lich-lop/${item.classId}`}>{item.title ?? 'Lớp tập'}</Link> : item.title ?? 'PT cá nhân'}</h3>
            <p>{formatClubTime(item.startAt)} · {trainer ? item.memberName : item.trainerName}</p>
          </div>
          <div className="line-actions"><Status value={item.status} />
            {item.status === 'CONFIRMED' && upcoming && <button className="button-secondary" type="button" onClick={() => setSelection({ item, operation: 'cancel' })}>Hủy lịch</button>}
            {trainer && item.status === 'CONFIRMED' && !upcoming && <>
              <button className="button-primary" type="button" onClick={() => setSelection({ item, operation: 'attend' })}>Hoàn thành</button>
              <button className="button-secondary" type="button" onClick={() => setSelection({ item, operation: 'noShow' })}>Vắng mặt</button>
            </>}
          </div>
        </article>
      })}
      {result.data && <Pager data={result.data} onPage={setPage} />}
      {selection && <BookingAction
        {...selection} kind={selection.item.classId ? 'class' : 'pt'} close={() => setSelection(undefined)}
        saved={() => { setSelection(undefined); setSuccess('Đã cập nhật lịch tập.'); result.reload() }}
      />}
    </section>
  )
}
