import { Plus } from 'lucide-react'
import { useState, type FormEvent } from 'react'
import { useOutletContext } from 'react-router-dom'
import { FormField } from '../../components/FormField'
import { Dialog, Feedback, formText, PageHeader, Pager, ResourceNotice, SelectField, Status } from '../../components/Operations'
import { useSession } from '../../contexts/SessionContext'
import { canManage } from '../../routes/coreAccess'
import type { UserSummary } from '../../services/auth'
import { displayMoney } from '../../services/clubTime'
import { mutate, queryPath, useResource, type Page } from '../../services/coreApi'
import type { AccessWindow, MembershipPlan } from '../../services/coreTypes'
import { useFormAction } from '../auth/useFormAction'

export const services: Record<string, string> = { GYM: 'Gym', PT: 'PT cá nhân', YOGA: 'Yoga', GROUP_GYM: 'Gym nhóm', ZUMBA: 'Zumba', BOXING: 'Boxing' }
const weekdays = ['Thứ hai', 'Thứ ba', 'Thứ tư', 'Thứ năm', 'Thứ sáu', 'Thứ bảy', 'Chủ nhật']

export function PlansPage() {
  const profile = useOutletContext<UserSummary>()
  const [page, setPage] = useState(1)
  const [selected, setSelected] = useState<MembershipPlan | 'new' | 'delete' | null>(null)
  const [planToDelete, setPlanToDelete] = useState<MembershipPlan>()
  const [success, setSuccess] = useState('')
  const result = useResource<Page<MembershipPlan>>(queryPath('/membership-plans', { page }), true)
  const manage = canManage(profile)

  function saved(message: string) {
    setSelected(null)
    setSuccess(message)
    result.reload()
  }

  return (
    <>
      <PageHeader title="Gói tập" description="Xem quyền sử dụng, thời hạn và giá của từng gói." action={manage &&
        <button className="button-primary" type="button" onClick={() => setSelected('new')}><Plus size={17} /> Thêm gói</button>
      } />
      <Feedback success={success} />
      <ResourceNotice {...result} empty={result.data?.data.length === 0 ? 'Chưa có gói tập phù hợp.' : undefined} />
      {result.data && <>
        <div className="operation-grid">
          {result.data.data.map((plan) => (
            <article className="panel plan-card" key={plan.id}>
              <div className="line-actions"><span className="mono">{plan.code}</span><Status value={plan.isActive ? 'ACTIVE' : 'DISABLED'} /></div>
              <h2>{plan.name}</h2>
              {plan.description && <p>{plan.description}</p>}
              <strong className="plan-price">{displayMoney(plan.priceVnd)}</strong>
              <p>{plan.durationValue} {plan.durationUnit === 'MONTH' ? 'tháng' : 'ngày'}{plan.ptSessions ? ` · ${plan.ptSessions} buổi PT` : ''}</p>
              <div className="line-actions">{plan.serviceCodes.map((code) => <span className="status-pill" key={code}>{services[code] ?? code}</span>)}</div>
              {manage && <div className="line-actions plan-actions">
                <button type="button" className="button-secondary" onClick={() => setSelected(plan)}>Sửa</button>
                <button type="button" className="button-secondary danger-text" onClick={() => { setPlanToDelete(plan); setSelected('delete') }}>Xóa</button>
              </div>}
            </article>
          ))}
        </div>
        <Pager data={result.data} onPage={setPage} />
      </>}
      {selected === 'delete' && planToDelete && <DeletePlan plan={planToDelete} close={() => setSelected(null)} saved={saved} />}
      {selected && selected !== 'delete' && <PlanEditor plan={selected === 'new' ? undefined : selected} close={() => setSelected(null)} saved={saved} />}
    </>
  )
}

function PlanEditor({ plan, close, saved }: { plan?: MembershipPlan; close: () => void; saved: (message: string) => void }) {
  const { session, setSession } = useSession()
  const action = useFormAction(() => setSession(null))
  const [windows, setWindows] = useState<AccessWindow[]>(plan?.accessWindows ?? [])

  function setWindow(index: number, patch: Partial<AccessWindow>) {
    setWindows((values) => values.map((value, offset) => offset === index ? { ...value, ...patch } : value))
  }

  function save(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (!session) return
    const form = new FormData(event.currentTarget)
    const body = {
      code: formText(form, 'code'), name: formText(form, 'name'), description: formText(form, 'description'),
      serviceCodes: form.getAll('serviceCodes'), durationValue: Number(form.get('durationValue')), durationUnit: formText(form, 'durationUnit'),
      ptSessions: Number(form.get('ptSessions')) || null, priceVnd: formText(form, 'priceVnd'), accessWindows: windows,
      isActive: form.get('active') === 'on',
    }
    void action.submit(async () => {
      await mutate(session.accessToken, plan ? `/membership-plans/${plan.id}` : '/membership-plans', plan ? 'PATCH' : 'POST', body)
      saved('Đã lưu gói tập.')
    })
  }

  return (
    <Dialog title={plan ? 'Sửa gói tập' : 'Thêm gói tập'} close={close}>
      <form className="form-stack" onSubmit={save}>
        <Feedback error={action.error} />
        <div className="field-grid">
          <FormField label="Mã gói" name="code" required maxLength={48} defaultValue={plan?.code} />
          <FormField label="Tên gói" name="name" required maxLength={160} defaultValue={plan?.name} />
          <FormField label="Thời hạn" name="durationValue" type="number" min="1" required defaultValue={plan?.durationValue} />
          <SelectField label="Đơn vị" name="durationUnit" defaultValue={plan?.durationUnit ?? 'MONTH'}><option value="MONTH">Tháng</option><option value="DAY">Ngày</option></SelectField>
          <FormField label="Số buổi PT" name="ptSessions" type="number" min="1" max="1000" defaultValue={plan?.ptSessions ?? ''} />
          <FormField label="Giá gói (₫)" name="priceVnd" inputMode="numeric" pattern="[1-9][0-9]{0,18}" required defaultValue={plan?.priceVnd} />
          <FormField label="Mô tả" name="description" maxLength={5000} defaultValue={plan?.description ?? ''} />
        </div>
        <fieldset><legend>Dịch vụ được sử dụng</legend><div className="line-actions mt-2">{Object.entries(services).map(([key, label]) =>
          <label key={key} className="checkbox-label"><input type="checkbox" name="serviceCodes" value={key} defaultChecked={plan?.serviceCodes.includes(key)} /> {label}</label>
        )}</div></fieldset>
        <fieldset className="form-stack">
          <legend>Khung giờ vào cửa</legend>
          {windows.length === 0 && <p className="muted">Dùng giờ mở cửa phòng tập.</p>}
          {windows.map((window, index) => <div className="filter-bar" key={index}>
            <SelectField label="Ngày" value={window.weekday} onChange={(event) => setWindow(index, { weekday: Number(event.target.value) })}>
              {weekdays.map((name, day) => <option key={name} value={day + 1}>{name}</option>)}
            </SelectField>
            <FormField label="Từ (HH:mm)" pattern="[0-2][0-9]:[0-5][0-9]" required value={window.opensAt} onChange={(event) => setWindow(index, { opensAt: event.target.value })} />
            <FormField label="Đến (HH:mm)" pattern="[0-2][0-9]:[0-5][0-9]" required value={window.closesAt} onChange={(event) => setWindow(index, { closesAt: event.target.value })} />
            <button className="button-secondary" type="button" onClick={() => setWindows((values) => values.filter((_, offset) => offset !== index))}>Bỏ khung</button>
          </div>)}
          <button type="button" className="button-secondary justify-self-start" onClick={() => setWindows((values) => [...values, { weekday: 1, opensAt: '06:00', closesAt: '22:00' }])}>Thêm khung giờ</button>
        </fieldset>
        <label className="checkbox-label"><input type="checkbox" name="active" defaultChecked={plan?.isActive ?? true} /> Đang mở bán</label>
        <button className="button-primary justify-self-start" type="submit" disabled={action.submitting}>Lưu gói tập</button>
      </form>
    </Dialog>
  )
}

function DeletePlan({ plan, close, saved }: { plan: MembershipPlan; close: () => void; saved: (message: string) => void }) {
  const { session, setSession } = useSession()
  const action = useFormAction(() => setSession(null))

  return (
    <Dialog title="Xóa gói tập" close={close}>
      <div className="form-stack">
        <p>Xóa gói <strong>{plan.name}</strong> khỏi danh mục?</p>
        <Feedback error={action.error} />
        <button className="button-primary justify-self-start" type="button" disabled={action.submitting} onClick={() => {
          if (!session) return
          void action.submit(async () => { await mutate(session.accessToken, `/membership-plans/${plan.id}`, 'DELETE'); saved('Đã xóa gói tập.') })
        }}>Xác nhận xóa</button>
      </div>
    </Dialog>
  )
}
