import { useState, type FormEvent } from 'react'
import { Link, useOutletContext, useParams } from 'react-router-dom'
import { FormField } from '../../components/FormField'
import { Dialog, Feedback, formText, PageHeader, Pager, ResourceNotice, SelectField } from '../../components/Operations'
import { useSession } from '../../contexts/SessionContext'
import type { UserSummary } from '../../services/auth'
import type { Trainer } from '../../services/bookingTypes'
import { displayDate, vietnamDate } from '../../services/clubTime'
import { mutate, queryPath, useResource, type Page } from '../../services/coreApi'
import type { Member } from '../../services/coreTypes'
import { useFormAction } from '../auth/useFormAction'
import { HealthRecords } from '../members/HealthRecords'

type Assignment = {
  id: string
  memberId: string
  memberName: string
  startsOn: string
  endsOn: string | null
}

export function TrainerAssignmentsPage({ own = false }: { own?: boolean }) {
  const profile = useOutletContext<UserSummary>()
  const { id } = useParams()
  const trainerId = own ? profile.trainerId : id
  if (!trainerId) return <PageHeader title="Chưa có hồ sơ huấn luyện viên" />
  return <AssignmentList key={trainerId} trainerId={trainerId} own={own} />
}

function AssignmentList({ trainerId, own }: { trainerId: string; own: boolean }) {
  const [page, setPage] = useState(1)
  const [editing, setEditing] = useState<Assignment | 'create'>()
  const [selected, setSelected] = useState<Assignment>()
  const [notice, setNotice] = useState('')
  const trainer = useResource<Trainer>(own ? null : `/trainers/${trainerId}`)
  const result = useResource<Page<Assignment>>(queryPath(`/trainers/${trainerId}/assignments`, { page }), true)
  const today = vietnamDate()

  return <>
    {!own && <Link className="text-link back-link" to="/quan-tri/huan-luyen-vien">Danh sách huấn luyện viên</Link>}
    <PageHeader title="Hội viên phụ trách" description={trainer.data?.fullName ?? (own ? 'Theo dõi hội viên đang được phân công.' : undefined)}
      action={!own && trainer.data?.isActive && <button className="button-primary" type="button" onClick={() => setEditing('create')}>Phân công hội viên</button>} />
    <Feedback success={notice} />
    <ResourceNotice {...trainer} />
    <section className="panel operation-panel">
      <ResourceNotice {...result} empty={result.data?.data.length === 0 ? 'Chưa có phân công.' : undefined} />
      {result.data?.data.map((item) => {
        const current = item.startsOn <= today && (!item.endsOn || item.endsOn >= today)
        return <article className="membership-row" key={item.id}>
          <div><h2>{item.memberName}</h2><p>{displayDate(item.startsOn)} – {item.endsOn ? displayDate(item.endsOn) : 'Chưa định ngày kết thúc'}</p></div>
          {own && current && <button className="button-secondary" type="button" onClick={() => setSelected(item)}>Xem chỉ số InBody</button>}
          {!own && <div className="line-actions">
            <Link className="button-secondary" to={`/quan-tri/hoi-vien/${item.memberId}`}>Xem hồ sơ</Link>
            {trainer.data?.isActive && <button className="button-secondary" type="button" onClick={() => setEditing(item)}>Sửa thời hạn</button>}
          </div>}
        </article>
      })}
      {result.data && <Pager data={result.data} onPage={setPage} />}
    </section>
    {selected && <Dialog title={`Chỉ số InBody · ${selected.memberName}`} close={() => setSelected(undefined)}>
      <HealthRecords memberId={selected.memberId} canWrite={false} />
    </Dialog>}
    {editing && <AssignmentEditor trainerId={trainerId} item={editing === 'create' ? undefined : editing}
      close={() => setEditing(undefined)} saved={() => { setEditing(undefined); setNotice('Đã lưu phân công.'); result.reload() }} />}
  </>
}

function AssignmentEditor({ trainerId, item, close, saved }: {
  trainerId: string
  item?: Assignment
  close: () => void
  saved: () => void
}) {
  const { session, setSession } = useSession()
  const action = useFormAction(() => setSession(null))
  const [search, setSearch] = useState('')
  const members = useResource<Page<Member>>(item ? null : queryPath('/members', { q: search, status: 'ACTIVE', pageSize: 20 }), true)

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (!session) return
    const form = new FormData(event.currentTarget)
    const dates = { startsOn: formText(form, 'startsOn'), endsOn: formText(form, 'endsOn') || null }
    const base = `/trainers/${trainerId}/assignments`
    void action.submit(async () => {
      await mutate(session.accessToken, item ? `${base}/${item.id}` : base, item ? 'PATCH' : 'POST',
        item ? dates : { ...dates, memberId: formText(form, 'memberId') })
      saved()
    })
  }

  return <Dialog title={item ? 'Sửa thời hạn phân công' : 'Phân công hội viên'} close={close} locked={action.submitting}>
    <form className="form-stack" onSubmit={submit}>
      <Feedback error={action.error} />
      {item ? <p>{item.memberName}</p> : <>
        <FormField label="Tìm hội viên" value={search} onChange={(event) => setSearch(event.target.value)} />
        <ResourceNotice {...members} />
        <SelectField label="Hội viên" name="memberId" required>
          <option value="">Chọn hội viên</option>
          {members.data?.data.map((member) => <option key={member.id} value={member.id}>{member.fullName} · {member.code}</option>)}
        </SelectField>
      </>}
      <FormField label="Ngày bắt đầu" name="startsOn" type="date" required defaultValue={item?.startsOn ?? vietnamDate()} />
      <FormField label="Ngày kết thúc" name="endsOn" type="date" defaultValue={item?.endsOn ?? ''} />
      <button className="button-primary justify-self-start" type="submit" disabled={action.submitting}>Lưu phân công</button>
    </form>
  </Dialog>
}
