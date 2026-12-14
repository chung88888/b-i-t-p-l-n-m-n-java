import { ArrowLeft, Pencil } from 'lucide-react'
import { useState } from 'react'
import { Link, useOutletContext, useParams, useSearchParams } from 'react-router-dom'
import { Dialog, Feedback, PageHeader, Pager, ResourceNotice, Status } from '../../components/Operations'
import { useSession } from '../../contexts/SessionContext'
import { canManage, canOperate } from '../../routes/coreAccess'
import type { UserSummary } from '../../services/auth'
import { displayDate, displayMoney, formatClubTime } from '../../services/clubTime'
import { mutate, queryPath, useResource, type Page } from '../../services/coreApi'
import type { Member } from '../../services/coreTypes'
import { useFormAction } from '../auth/useFormAction'
import { BookingHistory } from '../booking/BookingHistory'
import { CheckinHistory } from '../checkin/CheckinPage'
import { OrderManagement } from '../commerce/OrderManagement'
import { MemberMemberships } from '../membership/MemberMemberships'
import { HealthRecords } from './HealthRecords'
import { MemberAccountLink } from './MemberAccountLink'
import { genders, MemberEditor } from './MemberEditor'

type Payment = { id: string; amountVnd: string; method: string; status: string; confirmedAt: string }

export function MemberDetailPage({ self = false }: { self?: boolean }) {
  const profile = useOutletContext<UserSummary>()
  const params = useParams()
  const memberId = self ? profile.memberId : params.id
  if (!memberId) return <PageHeader title="Chưa có hồ sơ hội viên" />
  return <MemberDetail key={memberId} memberId={memberId} profile={profile} self={self} />
}

function MemberDetail({ memberId, profile, self }: { memberId: string; profile: UserSummary; self: boolean }) {
  const member = useResource<Member>(`/members/${memberId}`)
  const [query, setQuery] = useSearchParams()
  const [editor, setEditor] = useState(false)
  const [archive, setArchive] = useState(false)
  const [accountLink, setAccountLink] = useState(false)
  const [notice, setNotice] = useState('')
  const canHealth = canOperate(profile, 'HEALTH_RECORDS_WRITE')
  const canPayment = canOperate(profile, 'PAYMENTS_CONFIRM')
  const tabs = [
    { id: 'ho-so', name: 'Hồ sơ' },
    { id: 'goi-tap', name: 'Gói đã đăng ký' },
    { id: 'lich-tap', name: 'Lịch tập' },
    ...(self || canHealth ? [{ id: 'inbody', name: 'InBody' }] : []),
    ...(self || canOperate(profile, 'CHECKIN_WRITE') ? [{ id: 'checkin', name: 'Lượt vào' }] : []),
    ...(self || canPayment ? [{ id: 'thanh-toan', name: 'Thanh toán' }] : []),
    ...(self || canOperate(profile, 'FOOD_ORDERS_MANAGE') ? [{ id: 'do-an', name: 'Đơn đồ ăn' }] : []),
  ]
  const active = tabs.find((tab) => tab.id === query.get('tab'))?.id ?? 'ho-so'

  return (
    <>
      {!self && <Link className="text-link back-link" to="/quan-tri/hoi-vien"><ArrowLeft size={16} /> Danh sách hội viên</Link>}
      <PageHeader title={member.data?.fullName ?? 'Hồ sơ hội viên'} description={member.data && `Mã hội viên · ${member.data.code}`} action={member.data && <Status value={member.data.status} />} />
      <ResourceNotice {...member} />
      {member.data && <>
        <nav className="record-tabs" aria-label="Thông tin hội viên">
          {tabs.map((tab) => <button key={tab.id} type="button" aria-current={active === tab.id ? 'page' : undefined} onClick={() => setQuery({ tab: tab.id })}>{tab.name}</button>)}
        </nav>
        <Feedback success={notice} />
        {active === 'ho-so' && <section className="panel operation-panel">
          <div className="section-heading"><h2>Thông tin cá nhân</h2><div className="line-actions">
            {member.data.status !== 'ARCHIVED' && <button type="button" className="button-secondary" onClick={() => setEditor(true)}><Pencil size={15} /> Sửa hồ sơ</button>}
            {member.data.status === 'ACTIVE' && (self || (member.data.email && !member.data.accountLinked)) &&
              <button type="button" className="button-secondary" onClick={() => setAccountLink(true)}>
                {self ? 'Liên kết hồ sơ tại quầy' : 'Cấp mã liên kết'}
              </button>}
            {!self && canManage(profile) && member.data.status !== 'ARCHIVED' &&
              <button type="button" className="button-secondary danger-text" onClick={() => setArchive(true)}>Lưu trữ</button>}
          </div></div>
          <dl className="profile-details">
            <div><dt>Ngày sinh</dt><dd>{displayDate(member.data.birthDate)}</dd></div>
            <div><dt>Giới tính</dt><dd>{genders[member.data.gender as keyof typeof genders] ?? '—'}</dd></div>
            <div><dt>Email</dt><dd>{member.data.email ?? '—'}</dd></div>
            <div><dt>Điện thoại</dt><dd>{member.data.phone ?? '—'}</dd></div>
            <div><dt>Địa chỉ</dt><dd>{member.data.address ?? '—'}</dd></div>
            <div><dt>Ngày đăng ký</dt><dd>{displayDate(member.data.registeredOn)}</dd></div>
            {!self && <div><dt>Ghi chú</dt><dd>{member.data.notes ?? '—'}</dd></div>}
          </dl>
        </section>}
        {active === 'goi-tap' && <MemberMemberships memberId={memberId} staff={!self} canPay={!self && canPayment} />}
        {active === 'lich-tap' && <BookingHistory path={`/members/${memberId}/bookings`} />}
        {active === 'inbody' && <HealthRecords memberId={memberId} canWrite={!self && canHealth} />}
        {active === 'checkin' && <CheckinHistory memberId={memberId} />}
        {active === 'thanh-toan' && <PaymentHistory memberId={memberId} />}
        {active === 'do-an' && <OrderManagement kind="food" memberId={memberId} own={self} embedded />}
        {accountLink && <MemberAccountLink memberId={memberId} self={self} close={() => setAccountLink(false)} />}
        {editor && <MemberEditor member={member.data} self={self} close={() => setEditor(false)} saved={() => {
          setEditor(false)
          member.reload()
          setNotice('Đã cập nhật hồ sơ.')
        }} />}
        {archive && <ArchiveMember member={member.data} close={() => setArchive(false)} saved={() => {
          setArchive(false)
          member.reload()
          setNotice('Đã lưu trữ hồ sơ.')
        }} />}
      </>}
    </>
  )
}

function ArchiveMember({ member, close, saved }: { member: Member; close: () => void; saved: () => void }) {
  const { session, setSession } = useSession()
  const action = useFormAction(() => setSession(null))

  return (
    <Dialog title="Lưu trữ hồ sơ hội viên" close={close}>
      <div className="form-stack">
        <p>Lưu trữ hồ sơ <strong>{member.fullName}</strong>? Lịch sử đã ghi nhận vẫn được lưu.</p>
        <Feedback error={action.error} />
        <button type="button" className="button-primary justify-self-start" disabled={action.submitting} onClick={() => {
          if (!session) return
          void action.submit(async () => { await mutate(session.accessToken, `/members/${member.id}`, 'DELETE'); saved() })
        }}>Xác nhận lưu trữ</button>
      </div>
    </Dialog>
  )
}

function PaymentHistory({ memberId }: { memberId: string }) {
  const [page, setPage] = useState(1)
  const result = useResource<Page<Payment>>(queryPath(`/members/${memberId}/payments`, { page }), true)

  return (
    <section className="panel operation-panel">
      <div className="section-heading"><h2>Lịch sử thanh toán</h2></div>
      <ResourceNotice {...result} empty={result.data?.data.length === 0 ? 'Chưa có khoản tiền đã xác nhận.' : undefined} />
      {result.data && result.data.data.length > 0 && <div className="table-wrap"><table className="data-table">
        <thead><tr><th>Thời gian</th><th>Số tiền</th><th>Phương thức</th></tr></thead>
        <tbody>{result.data.data.map((pay) => <tr key={pay.id}><td>{formatClubTime(pay.confirmedAt)}</td><td>{displayMoney(pay.amountVnd)}</td><td>{pay.method === 'CASH' ? 'Tiền mặt' : 'Chuyển khoản'}</td></tr>)}</tbody>
      </table></div>}
      {result.data && <Pager data={result.data} onPage={setPage} />}
    </section>
  )
}
