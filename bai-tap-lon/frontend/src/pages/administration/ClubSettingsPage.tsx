import { Building2, Clock3, Plus, Trash2 } from 'lucide-react'
import { useRef, useState, type FormEvent } from 'react'
import { FormField } from '../../components/FormField'
import { Feedback, formText, PageHeader, ResourceNotice } from '../../components/Operations'
import { useSession } from '../../contexts/SessionContext'
import { mutate, useResource } from '../../services/coreApi'
import type { AccessWindow } from '../../services/coreTypes'
import { useFormAction } from '../auth/useFormAction'
import { closingPattern, openingPattern, validateClubHours, weekdays } from './settingsHours'
import './administration.css'

type Club = { name: string; timezone: string; openingHours: AccessWindow[]; expiryReminderDays: number }
type WindowDraft = AccessWindow & { id: number }
const editRows = (windows: AccessWindow[]) => windows.map((window, id) => ({ ...window, id }))

export function ClubSettingsPage() {
  const result = useResource<Club>('/settings/club')
  return <>
    <PageHeader title="Cài đặt phòng tập" description="Quản lý giờ mở cửa và thời điểm nhắc gói tập sắp hết hạn." />
    <ResourceNotice {...result} />
    {result.data && <ClubSettingsForm initial={result.data} />}
  </>
}

function ClubSettingsForm({ initial }: { initial: Club }) {
  const { session, setSession } = useSession()
  const action = useFormAction(() => setSession(null))
  const [source, setSource] = useState(initial)
  const [windows, setWindows] = useState<WindowDraft[]>(() => editRows(initial.openingHours))
  const [formVersion, setFormVersion] = useState(0)
  const [validation, setValidation] = useState('')
  const [notice, setNotice] = useState('')
  const nextId = useRef(initial.openingHours.length)

  function setWindow(id: number, field: 'opensAt' | 'closesAt', value: string) {
    setWindows((current) => current.map((window) => window.id === id ? { ...window, [field]: value } : window))
    setValidation('')
    setNotice('')
  }

  function addWindow(weekday: number) {
    const id = nextId.current++
    setWindows((current) => [...current, { id, weekday, opensAt: '06:00', closesAt: '22:00' }])
    setValidation('')
    setNotice('')
  }

  function reset(club: Club) {
    setWindows(editRows(club.openingHours))
    nextId.current = club.openingHours.length
    setValidation('')
    setFormVersion((version) => version + 1)
  }

  function save(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (!session) return
    const form = new FormData(event.currentTarget)
    const openingHours = windows.map(({ weekday, opensAt, closesAt }) => ({
      weekday, opensAt: opensAt.trim(), closesAt: closesAt.trim(),
    }))
    const error = validateClubHours(openingHours)
    if (error) {
      setValidation(error)
      return
    }
    setValidation('')
    setNotice('')
    void action.submit(async () => {
      const updated = await mutate<Club>(session.accessToken, '/settings/club', 'PATCH', {
        name: formText(form, 'name'), expiryReminderDays: Number(formText(form, 'expiryReminderDays')), openingHours,
      })
      setSource(updated)
      reset(updated)
      setNotice('Đã lưu cấu hình phòng tập.')
    })
  }

  return <form className="admin-settings-form" onSubmit={save} key={formVersion}>
    <Feedback error={action.error} success={notice} />
    {validation && <p className="notice" role="alert">{validation}</p>}
    <section className="panel admin-settings-panel" aria-labelledby="club-identity">
      <h2 id="club-identity"><Building2 size={20} aria-hidden="true" /> Thông tin chung</h2>
      <div className="admin-settings-fields">
        <FormField label="Tên phòng tập" name="name" required maxLength={160} defaultValue={source.name} />
        <FormField label="Nhắc trước khi gói hết hạn (ngày)" name="expiryReminderDays" required type="number" min={0} max={365} defaultValue={source.expiryReminderDays} />
        <FormField label="Múi giờ" value={source.timezone} readOnly />
      </div>
    </section>
    <section className="panel admin-settings-panel" aria-labelledby="club-open-hours">
      <h2 id="club-open-hours"><Clock3 size={20} aria-hidden="true" /> Giờ mở cửa</h2>
      <p className="muted">Khung giờ dùng định dạng 24 giờ. Nhập 24:00 ở ô giờ đóng nếu mở tới hết ngày. Ngày không có khung giờ sẽ đóng cửa.</p>
      <ul className="admin-settings-week">
        {weekdays.map((day, dayIndex) => {
          const weekday = dayIndex + 1
          const rows = windows.filter((window) => window.weekday === weekday)
          return <li key={day}>
            <div className="admin-settings-day"><h3>{day}</h3>{rows.length === 0 && <span className="status-pill" data-status="DISABLED">Đóng cửa</span>}</div>
            <div className="admin-settings-windows">
              {rows.map((row, index) => <div className="admin-settings-window" key={row.id}>
                <FormField label={`Giờ mở ${day.toLowerCase()} ${index + 1}`} value={row.opensAt} required maxLength={5} pattern={openingPattern}
                  onChange={(event) => setWindow(row.id, 'opensAt', event.target.value)} />
                <FormField label={`Giờ đóng ${day.toLowerCase()} ${index + 1}`} value={row.closesAt} required maxLength={5} pattern={closingPattern}
                  onChange={(event) => setWindow(row.id, 'closesAt', event.target.value)} />
                <button type="button" className="button-secondary danger-text" aria-label={`Bỏ khung ${day.toLowerCase()} ${index + 1}`}
                  onClick={() => { setWindows((current) => current.filter((window) => window.id !== row.id)); setValidation(''); setNotice('') }}>
                  <Trash2 size={16} aria-hidden="true" /><span>Bỏ</span>
                </button>
              </div>)}
              <button type="button" className="button-secondary" aria-label={`Thêm khung ${day.toLowerCase()}`}
                disabled={windows.length >= 70} onClick={() => addWindow(weekday)}><Plus size={16} aria-hidden="true" /> Thêm khung giờ</button>
            </div>
          </li>
        })}
      </ul>
    </section>
    <div className="line-actions admin-settings-actions">
      <button type="submit" className="button-primary" disabled={action.submitting}>{action.submitting ? 'Đang lưu…' : 'Lưu cấu hình'}</button>
      <button type="button" className="button-secondary" disabled={action.submitting} onClick={() => { reset(source); setNotice('') }}>Hủy thay đổi</button>
    </div>
  </form>
}
