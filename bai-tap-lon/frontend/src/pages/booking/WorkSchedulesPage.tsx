import { useState, type FormEvent } from 'react'
import { useOutletContext, useParams } from 'react-router-dom'
import { FormField } from '../../components/FormField'
import { Dialog, Feedback, formText, PageHeader, Pager, ResourceNotice, Status } from '../../components/Operations'
import { useSession } from '../../contexts/SessionContext'
import type { UserSummary } from '../../services/auth'
import type { Trainer, WorkSchedule } from '../../services/bookingTypes'
import { clubInputTime, formatClubTime, toClubInstant } from '../../services/clubTime'
import { mutate, queryPath, useResource, type Page } from '../../services/coreApi'
import { useFormAction } from '../auth/useFormAction'

type Selection = { item?: WorkSchedule; remove?: boolean }

export function WorkSchedulesPage({ own = false }: { own?: boolean }) {
  const profile = useOutletContext<UserSummary>()
  const params = useParams()
  const id = own ? profile.trainerId : params.id
  return id ? <WorkSchedules key={id} trainerId={id} /> : <PageHeader title="Chưa có hồ sơ huấn luyện viên" />
}

function WorkSchedules({ trainerId }: { trainerId: string }) {
  const [page, setPage] = useState(1)
  const [selection, setSelection] = useState<Selection>()
  const [notice, setNotice] = useState('')
  const trainer = useResource<Trainer>(`/trainers/${trainerId}`)
  const result = useResource<Page<WorkSchedule>>(queryPath(`/trainers/${trainerId}/work-schedules`, { page }), true)

  return (
    <>
      <PageHeader title="Ca làm việc" description={trainer.data?.fullName} action={<button className="button-primary" type="button" onClick={() => setSelection({})}>Thêm ca làm</button>} />
      <Feedback success={notice} />
      <section className="panel operation-panel">
        <ResourceNotice {...result} empty={result.data?.data.length === 0 ? 'Chưa có ca làm.' : undefined} />
        {result.data?.data.map((item) => (
          <article className="membership-row" key={item.id}>
            <div><h3>{formatClubTime(item.startAt)} – {formatClubTime(item.endAt)}</h3></div>
            <div className="line-actions"><Status value={item.status} />
              {item.status === 'ACTIVE' && <>
                <button className="button-secondary" type="button" onClick={() => setSelection({ item })}>Sửa ca</button>
                <button className="button-secondary danger-text" type="button" onClick={() => setSelection({ item, remove: true })}>Hủy ca</button>
              </>}
            </div>
          </article>
        ))}
        {result.data && <Pager data={result.data} onPage={setPage} />}
      </section>
      {selection && <WorkEditor {...selection} trainerId={trainerId} close={() => setSelection(undefined)} saved={() => {
        setNotice(selection.remove ? 'Đã hủy ca.' : 'Đã lưu ca.')
        setSelection(undefined)
        result.reload()
      }} />}
    </>
  )
}

function WorkEditor({ trainerId, item, remove, close, saved }: Selection & { trainerId: string; close: () => void; saved: () => void }) {
  const { session, setSession } = useSession()
  const action = useFormAction(() => setSession(null))

  function save(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (!session) return
    const form = new FormData(event.currentTarget)
    const path = `/trainers/${trainerId}/work-schedules${item ? `/${item.id}` : ''}`
    void action.submit(async () => {
      const body = remove ? undefined : { startAt: toClubInstant(formText(form, 'startAt')), endAt: toClubInstant(formText(form, 'endAt')) }
      await mutate(session.accessToken, path, remove ? 'DELETE' : item ? 'PATCH' : 'POST', body)
      saved()
    })
  }

  return (
    <Dialog title={remove ? 'Hủy ca' : item ? 'Sửa ca làm' : 'Thêm ca làm'} close={close}>
      <form className="form-stack" onSubmit={save}>
        <Feedback error={action.error} />
        {remove ? <p>Xác nhận hủy ca làm hiện tại?</p> : <div className="field-grid">
          <FormField name="startAt" label="Bắt đầu (giờ Việt Nam)" type="datetime-local" defaultValue={item && clubInputTime(item.startAt)} required />
          <FormField name="endAt" label="Kết thúc (giờ Việt Nam)" type="datetime-local" defaultValue={item && clubInputTime(item.endAt)} required />
        </div>}
        <button className="button-primary justify-self-start" type="submit" disabled={action.submitting}>{remove ? 'Xác nhận hủy' : 'Lưu ca làm'}</button>
      </form>
    </Dialog>
  )
}
