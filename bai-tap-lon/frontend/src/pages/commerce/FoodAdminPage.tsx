import { useState, type FormEvent } from 'react'
import { useOutletContext } from 'react-router-dom'
import { FormField } from '../../components/FormField'
import { Dialog, Feedback, formText, PageHeader, Pager, ResourceNotice, SelectField, Status } from '../../components/Operations'
import { useSession } from '../../contexts/SessionContext'
import { canManage, canOperate } from '../../routes/coreAccess'
import type { UserSummary } from '../../services/auth'
import { displayMoney, formatClubTime } from '../../services/clubTime'
import type { Category, FoodItem, FoodStockEntry } from '../../services/commerceTypes'
import { mutate, queryPath, useResource, type Page } from '../../services/coreApi'
import { useFormAction } from '../auth/useFormAction'
import { CatalogDirectory } from './CatalogDirectories'
import { FoodMacros, FoodPhoto } from './FoodMenuPage'

export function FoodAdminPage() {
  const profile = useOutletContext<UserSummary>()
  const [section, setSection] = useState<'items' | 'categories'>('items')
  const [page, setPage] = useState(1)
  const [q, setQ] = useState('')
  const [editor, setEditor] = useState<{ item?: FoodItem; remove?: boolean }>()
  const [movement, setMovement] = useState<FoodItem>()
  const result = useResource<Page<FoodItem>>(section === 'items' ? queryPath('/food-items', { page, q }) : null, true)
  const manage = canManage(profile)
  const stock = canOperate(profile, 'INVENTORY_WRITE')

  return <>
    <PageHeader title="Quản lý thực đơn" description="Cập nhật món ăn, khẩu phần, dinh dưỡng và tồn thực đơn tại quầy." action={manage && section === 'items' &&
      <button className="button-primary" type="button" onClick={() => setEditor({})}>Thêm món</button>} />
    <nav className="record-tabs" aria-label="Danh mục thực đơn">
      <button type="button" aria-current={section === 'items' ? 'page' : undefined} onClick={() => setSection('items')}>Món ăn</button>
      <button type="button" aria-current={section === 'categories' ? 'page' : undefined} onClick={() => setSection('categories')}>Nhóm món</button>
    </nav>
    {section === 'categories' ? <CatalogDirectory manage={manage} resource="food-categories" /> : <>
      <form className="filter-bar" onSubmit={(event) => { event.preventDefault(); setQ(formText(new FormData(event.currentTarget), 'q')); setPage(1) }}>
        <FormField name="q" label="Tìm món" placeholder="Tên hoặc mã món" />
        <button type="submit" className="button-secondary">Tìm món</button>
      </form>
      <ResourceNotice {...result} empty={result.data?.data.length === 0 ? 'Chưa có món phù hợp.' : undefined} />
      <div className="food-grid">
        {result.data?.data.map((item) => <article className="panel food-card" key={item.id}>
          <FoodPhoto item={item} />
          <div className="food-card-body">
            <div className="line-actions"><span className="mono">{item.code}</span><Status value={item.isAvailable ? 'ACTIVE' : 'DISABLED'} /></div>
            <h2 className="food-title">{item.name}</h2>
            <FoodMacros values={item} />
            <p>{displayMoney(item.priceVnd)}{item.tracksStock ? ` · Tồn ${item.stockQuantity ?? 0}` : ' · Không theo dõi tồn'}</p>
            <div className="line-actions">
              {manage && <><button type="button" className="button-secondary" onClick={() => setEditor({ item })}>Sửa món</button>
                <button type="button" className="button-secondary danger-text" onClick={() => setEditor({ item, remove: true })}>Xóa món</button></>}
              {stock && item.tracksStock && <button type="button" className="button-secondary" onClick={() => setMovement(item)}>Tồn món</button>}
            </div>
          </div>
        </article>)}
      </div>
      {result.data && <Pager data={result.data} onPage={setPage} />}
    </>}
    {editor && <FoodEditor {...editor} close={() => setEditor(undefined)} saved={() => { setEditor(undefined); result.reload() }} />}
    {movement && <FoodStock item={movement} close={() => setMovement(undefined)} saved={result.reload} />}
  </>
}

const nutrition = [['calories', 'Calories (kcal)'], ['proteinG', 'Protein (g)'], ['carbohydrateG', 'Carbohydrate (g)'], ['fatG', 'Chất béo (g)']] as const

function FoodEditor({ item, remove, close, saved }: { item?: FoodItem; remove?: boolean; close: () => void; saved: () => void }) {
  const { session, setSession } = useSession()
  const action = useFormAction(() => setSession(null))
  const categories = useResource<Page<Category>>(remove ? null : '/food-categories?pageSize=100', true)

  function save(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (!session) return
    const form = new FormData(event.currentTarget)
    const macros = Object.fromEntries(nutrition.map(([key]) => [key, Number(form.get(key))]))
    const body = {
      code: formText(form, 'code'), name: formText(form, 'name'), description: formText(form, 'description'),
      imageUrl: formText(form, 'imageUrl') || null, categoryIds: form.getAll('categories'), priceVnd: formText(form, 'priceVnd'), ...macros,
      tracksStock: form.get('tracksStock') === 'on', isAvailable: form.get('isAvailable') === 'on',
    }
    void action.submit(async () => {
      await mutate(session.accessToken, item ? `/food-items/${item.id}` : '/food-items', remove ? 'DELETE' : item ? 'PATCH' : 'POST', remove ? undefined : body)
      saved()
    })
  }

  return <Dialog title={remove ? 'Xóa món' : item ? 'Sửa món ăn' : 'Thêm món ăn'} close={close} locked={action.submitting}>
    <form className="form-stack" onSubmit={save}>
      <Feedback error={action.error} />
      {remove ? <p>Xác nhận xóa <strong>{item?.name}</strong> khỏi thực đơn?</p> : <>
        <div className="field-grid">
          <FormField label="Mã món" name="code" required maxLength={48} defaultValue={item?.code} />
          <FormField label="Tên món" name="name" required maxLength={160} defaultValue={item?.name} />
          <FormField label="Giá bán (₫)" name="priceVnd" pattern="[1-9][0-9]{0,18}" inputMode="numeric" required defaultValue={item?.priceVnd} />
          <FormField label="Đường dẫn ảnh" name="imageUrl" defaultValue={item?.imageUrl ?? ''} />
          <FormField label="Mô tả" name="description" defaultValue={item?.description ?? ''} />
          {nutrition.map(([key, name]) => <FormField key={key} name={key} label={name} type="number" min="0" step={key === 'calories' ? '1' : '0.01'} defaultValue={item?.[key] ?? 0} required />)}
        </div>
        <fieldset><legend>Nhóm món</legend><ResourceNotice {...categories} />
          <div className="line-actions">{categories.data?.data.map((category) => <label key={category.id} className="checkbox-label">
            <input type="checkbox" name="categories" value={category.id} defaultChecked={item?.categoryIds.includes(category.id)} /> {category.name}
          </label>)}</div>
        </fieldset>
        <label className="checkbox-label"><input name="tracksStock" type="checkbox" defaultChecked={item?.tracksStock ?? true} /> Theo dõi số lượng</label>
        <label className="checkbox-label"><input name="isAvailable" type="checkbox" defaultChecked={item?.isAvailable ?? true} /> Đang mở bán</label>
      </>}
      <button className="button-primary justify-self-start" type="submit" disabled={action.submitting}>{remove ? 'Xác nhận xóa' : 'Lưu món'}</button>
    </form>
  </Dialog>
}

function FoodStock({ item, close, saved }: { item: FoodItem; close: () => void; saved: () => void }) {
  const { session, setSession } = useSession()
  const action = useFormAction(() => setSession(null))
  const [page, setPage] = useState(1)
  const [notice, setNotice] = useState('')
  const result = useResource<Page<FoodStockEntry>>(queryPath('/food-inventory-transactions', { foodItemId: item.id, page }), true)

  function save(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (!session) return
    const form = new FormData(event.currentTarget)
    void action.submit(async () => {
      await mutate(session.accessToken, '/food-inventory-transactions', 'POST', { foodItemId: item.id, type: formText(form, 'type'), quantity: Number(form.get('quantity')), reason: formText(form, 'reason') })
      setNotice('Đã ghi nhận thay đổi tồn món.')
      setPage(1)
      result.reload()
      saved()
    })
  }

  return <Dialog title={`Tồn món · ${item.name}`} close={close} locked={action.submitting}>
    <form className="form-stack" onSubmit={save}>
      <Feedback error={action.error} success={notice} />
      <div className="field-grid">
        <SelectField name="type" label="Giao dịch"><option value="RECEIPT">Nhập</option><option value="ISSUE">Xuất</option></SelectField>
        <FormField label="Số lượng" name="quantity" type="number" min={1} required />
        <FormField label="Lý do" name="reason" required maxLength={500} />
      </div>
      <button className="button-primary justify-self-start" type="submit" disabled={action.submitting}>Cập nhật tồn món</button>
    </form>
    <ResourceNotice {...result} empty={result.data?.data.length === 0 ? 'Chưa có giao dịch kho cho món này.' : undefined} />
    {result.data?.data.map((row) => <p className="history-row" key={row.id}>{formatClubTime(row.createdAt)} · {row.quantityDelta > 0 ? '+' : ''}{row.quantityDelta} · {row.reason ?? 'Bán tại quầy'}</p>)}
    {result.data && <Pager data={result.data} onPage={setPage} />}
  </Dialog>
}
