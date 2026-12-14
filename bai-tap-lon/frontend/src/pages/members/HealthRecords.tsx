import { useState, type FormEvent } from 'react'
import { Dialog, Feedback, formText, Pager, ResourceNotice } from '../../components/Operations'
import { FormField } from '../../components/FormField'
import { useSession } from '../../contexts/SessionContext'
import { clubInputTime, formatClubTime, toClubInstant } from '../../services/clubTime'
import { mutate, queryPath, useResource, type Page } from '../../services/coreApi'
import type { HealthRecord } from '../../services/coreTypes'
import { useFormAction } from '../auth/useFormAction'

const measurements = [
  { name: 'heightCm', label: 'Chiều cao (cm)', max: 300 },
  { name: 'weightKg', label: 'Cân nặng (kg)', max: 500 },
  { name: 'bodyFatPercent', label: 'Mỡ cơ thể (%)', max: 100 },
  { name: 'muscleMassKg', label: 'Khối lượng cơ (kg)', max: 500 },
]

export function HealthRecords({ memberId, canWrite }: { memberId: string; canWrite: boolean }) {
  const [page, setPage] = useState(1)
  const [adding, setAdding] = useState(false)
  const result = useResource<Page<HealthRecord>>(queryPath(`/members/${memberId}/health-records`, { page }), true)

  return (
    <section className="panel operation-panel" aria-label="Lịch sử InBody">
      <div className="section-heading"><h2>Chỉ số InBody</h2>{canWrite && <button className="button-secondary" type="button" onClick={() => setAdding(true)}>Ghi lần đo</button>}</div>
      <ResourceNotice {...result} empty={result.data?.data.length === 0 ? 'Chưa có lần đo.' : undefined} />
      {result.data && result.data.data.length > 0 && <div className="table-wrap">
        <table className="data-table"><thead><tr><th>Thời gian</th><th>Cao</th><th>Nặng</th><th>Mỡ cơ thể</th><th>Khối lượng cơ</th><th>Ghi chú</th></tr></thead>
          <tbody>{result.data.data.map((row) => <tr key={row.id}><td>{formatClubTime(row.measuredAt)}</td><td>{row.heightCm ?? '—'}</td><td>{row.weightKg ?? '—'}</td><td>{row.bodyFatPercent ?? '—'}</td><td>{row.muscleMassKg ?? '—'}</td><td>{[row.healthStatus, row.healthNotes].filter(Boolean).join(' · ') || '—'}</td></tr>)}</tbody>
        </table>
      </div>}
      {result.data && <Pager data={result.data} onPage={setPage} />}
      {adding && <HealthEditor memberId={memberId} close={() => setAdding(false)} saved={() => { setAdding(false); setPage(1); result.reload() }} />}
    </section>
  )
}

function HealthEditor({ memberId, close, saved }: { memberId: string; close: () => void; saved: () => void }) {
  const { session, setSession } = useSession()
  const action = useFormAction(() => setSession(null))

  function save(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (!session) return
    const form = new FormData(event.currentTarget)
    const numeric = Object.fromEntries(measurements.map(({ name }) => {
      const value = formText(form, name)
      return [name, value === '' ? null : Number(value)]
    }))
    void action.submit(async () => {
      await mutate(session.accessToken, `/members/${memberId}/health-records`, 'POST', {
        measuredAt: toClubInstant(formText(form, 'measuredAt')), ...numeric,
        healthNotes: formText(form, 'healthNotes') || null, healthStatus: formText(form, 'healthStatus') || null,
      })
      saved()
    })
  }

  return (
    <Dialog title="Ghi chỉ số InBody" close={close}>
      <form onSubmit={save} className="form-stack">
        <Feedback error={action.error} />
        <div className="field-grid">
          <FormField label="Thời gian đo (giờ Việt Nam)" name="measuredAt" type="datetime-local" required defaultValue={clubInputTime(new Date().toISOString())} />
          {measurements.map(({ name, label, max }) => <FormField key={name} label={label} name={name} type="number" min={name === 'bodyFatPercent' ? 0 : 0.01} max={max} step="0.01" />)}
          <FormField label="Tình trạng sức khỏe" name="healthStatus" maxLength={120} />
          <FormField label="Ghi chú sức khỏe" name="healthNotes" maxLength={1000} />
        </div>
        <button className="button-primary justify-self-start" type="submit" disabled={action.submitting}>Lưu kết quả đo</button>
      </form>
    </Dialog>
  )
}
