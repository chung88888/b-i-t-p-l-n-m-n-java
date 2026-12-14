import { useState, type FormEvent } from 'react'
import { Link } from 'react-router-dom'
import { FormField } from '../../components/FormField'
import { Dialog, Feedback, formText, PageHeader, Pager, ResourceNotice, Status } from '../../components/Operations'
import { useSession } from '../../contexts/SessionContext'
import type { Room, Trainer } from '../../services/bookingTypes'
import { mutate, queryPath, useResource, type Page } from '../../services/coreApi'
import { useFormAction } from '../auth/useFormAction'

type Resource = 'trainers' | 'rooms'
type Item = Trainer | Room
type Selection = { resource: Resource; item?: Item; deactivate?: boolean }

const nouns = { trainers: 'huấn luyện viên', rooms: 'phòng tập' }

export function TrainingCatalogPage() {
  const [selection, setSelection] = useState<Selection>()
  const [notice, setNotice] = useState('')
  const [revision, setRevision] = useState(0)

  return (
    <>
      <PageHeader title="Huấn luyện viên và phòng tập" description="Thiết lập người dạy, phòng và ca làm việc trước khi tạo lịch." />
      <Feedback success={notice} />
      <div className="form-stack">
        <TrainingCatalog key={`trainers-${revision}`} resource="trainers" edit={setSelection} />
        <TrainingCatalog key={`rooms-${revision}`} resource="rooms" edit={setSelection} />
      </div>
      {selection && <CatalogEditor {...selection} close={() => setSelection(undefined)} saved={() => {
        setNotice(selection.deactivate ? 'Đã ngừng hoạt động.' : 'Đã lưu danh mục.')
        setSelection(undefined)
        setRevision((current) => current + 1)
      }} />}
    </>
  )
}

function TrainingCatalog({ resource, edit }: { resource: Resource; edit: (selection: Selection) => void }) {
  const [page, setPage] = useState(1)
  const result = useResource<Page<Item>>(queryPath(`/${resource}`, { page }), true)
  const trainers = resource === 'trainers'

  return (
    <section className="panel operation-panel">
      <div className="section-heading"><h2>{trainers ? 'Huấn luyện viên' : 'Phòng tập'}</h2>
        <button className="button-primary" type="button" onClick={() => edit({ resource })}>Thêm {nouns[resource]}</button>
      </div>
      <ResourceNotice {...result} empty={result.data?.data.length === 0 ? 'Chưa có mục nào.' : undefined} />
      {result.data?.data.map((item) => (
        <article className="membership-row" key={item.id}>
          <div>
            <h3>{'fullName' in item ? item.fullName : item.name}</h3>
            <p>{item.code} · {'fullName' in item ? item.specialties.join(', ') || `${item.yearsExperience} năm kinh nghiệm` : `Sức chứa ${item.capacity} người`}</p>
          </div>
          <div className="line-actions">
            <Status value={item.isActive ? 'ACTIVE' : 'DISABLED'} />
            {trainers && <>
              <Link className="button-secondary" to={`/quan-tri/huan-luyen-vien/${item.id}/ca-lam`}>Ca làm</Link>
              <Link className="button-secondary" to={`/quan-tri/huan-luyen-vien/${item.id}/hoi-vien`}>Phân công</Link>
            </>}
            <button className="button-secondary" type="button" onClick={() => edit({ resource, item })}>Sửa</button>
            {item.isActive && <button className="button-secondary danger-text" type="button" onClick={() => edit({ resource, item, deactivate: true })}>Ngừng hoạt động</button>}
          </div>
        </article>
      ))}
      {result.data && <Pager data={result.data} onPage={setPage} />}
    </section>
  )
}

function CatalogEditor({ resource, item, deactivate, close, saved }: Selection & { close: () => void; saved: () => void }) {
  const { session, setSession } = useSession()
  const action = useFormAction(() => setSession(null))
  const trainer = item && 'fullName' in item ? item : undefined
  const room = item && 'name' in item ? item : undefined
  const title = `${deactivate ? 'Ngừng hoạt động' : item ? 'Sửa' : 'Thêm'} ${nouns[resource]}`

  function save(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (!session) return
    const form = new FormData(event.currentTarget)
    const basic = { code: formText(form, 'code'), isActive: form.get('active') === 'on' }
    const body = resource === 'trainers'
      ? {
          ...basic, fullName: formText(form, 'fullName'),
          phone: formText(form, 'phone') || null, email: formText(form, 'email') || null,
          specialties: formText(form, 'specialties').split(',').map((value) => value.trim()).filter(Boolean),
          yearsExperience: Number(form.get('yearsExperience')), salaryVnd: formText(form, 'salaryVnd'),
          commissionRate: formText(form, 'commissionRate'), userId: formText(form, 'userId') || null,
        }
      : { ...basic, name: formText(form, 'name'), capacity: Number(form.get('capacity')) }

    void action.submit(async () => {
      await mutate(session.accessToken, item ? `/${resource}/${item.id}` : `/${resource}`, deactivate ? 'DELETE' : item ? 'PATCH' : 'POST', deactivate ? undefined : body)
      saved()
    })
  }

  return (
    <Dialog title={title} close={close}>
      <form className="form-stack" onSubmit={save}>
        <Feedback error={action.error} />
        {deactivate ? <p>Ngừng hoạt động mục <strong>{trainer?.fullName ?? room?.name}</strong>?</p> : <>
          <div className="field-grid">
            <FormField label="Mã" name="code" maxLength={48} required defaultValue={item?.code} />
            {resource === 'trainers' ? <>
              <FormField label="Họ tên" name="fullName" maxLength={180} required defaultValue={trainer?.fullName} />
              <FormField label="Điện thoại" name="phone" type="tel" maxLength={32} defaultValue={trainer?.phone} />
              <FormField label="Email" name="email" type="email" maxLength={254} defaultValue={trainer?.email} />
              <FormField label="Chuyên môn, ngăn cách bằng dấu phẩy" name="specialties" defaultValue={trainer?.specialties.join(', ')} />
              <FormField label="Số năm kinh nghiệm" name="yearsExperience" type="number" min={0} required defaultValue={trainer?.yearsExperience ?? 0} />
              <FormField label="Lương cơ bản (₫)" name="salaryVnd" inputMode="numeric" pattern="[0-9]{1,19}" required defaultValue={trainer?.salaryVnd ?? '0'} />
              <FormField label="Hoa hồng (%)" name="commissionRate" type="number" min={0} max={100} step="0.01" required defaultValue={trainer?.commissionRate ?? 0} />
              <FormField label="ID tài khoản huấn luyện viên" name="userId" inputMode="numeric" pattern="[1-9][0-9]{0,18}" defaultValue={trainer?.userId} />
            </> : <>
              <FormField label="Tên phòng" name="name" maxLength={160} required defaultValue={room?.name} />
              <FormField label="Sức chứa" name="capacity" type="number" min={1} required defaultValue={room?.capacity} />
            </>}
          </div>
          <label className="checkbox-label"><input name="active" type="checkbox" defaultChecked={item?.isActive ?? true} /> Đang hoạt động</label>
        </>}
        <button className="button-primary justify-self-start" type="submit" disabled={action.submitting}>{deactivate ? 'Xác nhận ngừng' : 'Lưu'}</button>
      </form>
    </Dialog>
  )
}
