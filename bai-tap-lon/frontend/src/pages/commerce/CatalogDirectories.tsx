import { useState, type FormEvent } from 'react'
import { FormField } from '../../components/FormField'
import { Dialog, Feedback, formText, Pager, ResourceNotice, Status } from '../../components/Operations'
import { useSession } from '../../contexts/SessionContext'
import type { Category, Supplier } from '../../services/commerceTypes'
import { mutate, queryPath, useResource, type Page } from '../../services/coreApi'
import { useFormAction } from '../auth/useFormAction'

type Directory = 'categories' | 'suppliers' | 'food-categories'
const names = { categories: 'Nhóm sản phẩm', suppliers: 'Nhà cung cấp', 'food-categories': 'Nhóm món ăn' }

export function CatalogDirectory({ resource, manage }: { resource: Directory; manage: boolean }) {
  const [page, setPage] = useState(1)
  const [edit, setEdit] = useState<{ item?: Supplier; remove?: boolean }>()
  const result = useResource<Page<Supplier>>(queryPath(`/${resource}`, { page }), true)

  return (
    <section className="panel operation-panel">
      <div className="section-heading"><h2>{names[resource]}</h2>{manage && <button className="button-primary" type="button" onClick={() => setEdit({})}>Thêm mục</button>}</div>
      <ResourceNotice {...result} empty={result.data?.data.length === 0 ? 'Chưa có mục nào.' : undefined} />
      {result.data?.data.map((item) => <article className="membership-row" key={item.id}>
        <div><h3>{item.name}</h3><p>{item.code}{item.phone ? ` · ${item.phone}` : ''}</p></div>
        <div className="line-actions"><Status value={item.isActive ? 'ACTIVE' : 'DISABLED'} />
          {manage && <><button className="button-secondary" type="button" onClick={() => setEdit({ item })}>Sửa</button>
            <button className="button-secondary danger-text" type="button" onClick={() => setEdit({ item, remove: true })}>Xóa</button></>}
        </div>
      </article>)}
      {result.data && <Pager data={result.data} onPage={setPage} />}
      {edit && <DirectoryEditor {...edit} resource={resource} close={() => setEdit(undefined)} saved={() => { setEdit(undefined); result.reload() }} />}
    </section>
  )
}

function DirectoryEditor({ resource, item, remove, close, saved }: { resource: Directory; item?: Supplier; remove?: boolean; close: () => void; saved: () => void }) {
  const { session, setSession } = useSession()
  const action = useFormAction(() => setSession(null))

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (!session) return
    const values = new FormData(event.currentTarget)
    const body: Omit<Category, 'id'> & Partial<Supplier> = {
      code: formText(values, 'code'), name: formText(values, 'name'), isActive: values.get('active') === 'on',
    }
    if (resource === 'suppliers') for (const field of ['phone', 'email', 'address'] as const) body[field] = formText(values, field)
    void action.submit(async () => {
      await mutate(session.accessToken, item ? `/${resource}/${item.id}` : `/${resource}`, remove ? 'DELETE' : item ? 'PATCH' : 'POST', remove ? undefined : body)
      saved()
    })
  }

  return (
    <Dialog title={`${remove ? 'Xóa' : item ? 'Sửa' : 'Thêm'} · ${names[resource]}`} close={close} locked={action.submitting}>
      <form className="form-stack" onSubmit={submit}>
        <Feedback error={action.error} />
        {remove ? <p>Xóa <strong>{item?.name}</strong> khỏi danh mục?</p> : <>
          <div className="field-grid">
            <FormField name="code" label="Mã" maxLength={48} defaultValue={item?.code} required />
            <FormField name="name" label="Tên" maxLength={160} defaultValue={item?.name} required />
            {resource === 'suppliers' && <>
              <FormField name="phone" label="Điện thoại" type="tel" defaultValue={item?.phone ?? ''} />
              <FormField name="email" label="Email" type="email" defaultValue={item?.email ?? ''} />
              <FormField name="address" label="Địa chỉ" defaultValue={item?.address ?? ''} />
            </>}
          </div>
          <label className="checkbox-label"><input name="active" type="checkbox" defaultChecked={item?.isActive ?? true} /> Đang hoạt động</label>
        </>}
        <button className="button-primary justify-self-start" type="submit" disabled={action.submitting}>{remove ? 'Xác nhận xóa' : 'Lưu'}</button>
      </form>
    </Dialog>
  )
}
