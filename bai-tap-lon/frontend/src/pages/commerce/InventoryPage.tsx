import { useState, type FormEvent } from 'react'
import { useOutletContext } from 'react-router-dom'
import { FormField } from '../../components/FormField'
import { Dialog, Feedback, formText, PageHeader, Pager, ResourceNotice, SelectField, Status } from '../../components/Operations'
import { useSession } from '../../contexts/SessionContext'
import { canManage, canOperate } from '../../routes/coreAccess'
import type { UserSummary } from '../../services/auth'
import { displayDate, displayMoney, formatClubTime } from '../../services/clubTime'
import type { Category, Product, StockEntry, Supplier } from '../../services/commerceTypes'
import { mutate, queryPath, useResource, type Page } from '../../services/coreApi'
import { useFormAction } from '../auth/useFormAction'
import { CatalogDirectory } from './CatalogDirectories'

export function InventoryPage() {
  const profile = useOutletContext<UserSummary>()
  const manage = canManage(profile)
  const stock = canOperate(profile, 'INVENTORY_WRITE')
  const [section, setSection] = useState('products')
  const [revision, setRevision] = useState(0)
  const sections = [['products', 'Sản phẩm'], ['categories', 'Danh mục'], ['suppliers', 'Nhà cung cấp'], ...(stock ? [['history', 'Nhập / xuất kho']] : [])]

  return <>
    <PageHeader title="Kho hàng" description="Quản lý sản phẩm, nhà cung cấp, số lượng theo lô và hạn sử dụng." />
    <nav className="record-tabs" aria-label="Quản lý kho">{sections.map(([key, label]) => <button key={key} type="button" aria-current={section === key ? 'page' : undefined} onClick={() => setSection(key)}>{label}</button>)}</nav>
    {section === 'products' && <Products key={revision} manage={manage} stock={stock} />}
    {section === 'categories' && <CatalogDirectory key={section} resource="categories" manage={manage} />}
    {section === 'suppliers' && <CatalogDirectory key={section} resource="suppliers" manage={manage} />}
    {section === 'history' && stock && <StockHistory changed={() => setRevision((value) => value + 1)} />}
  </>
}

function Products({ manage, stock }: { manage: boolean; stock: boolean }) {
  const [page, setPage] = useState(1)
  const [q, setQ] = useState('')
  const [categoryId, setCategory] = useState('')
  const [lowStock, setLowStock] = useState(false)
  const [edit, setEdit] = useState<{ item?: Product; remove?: boolean }>()
  const [movement, setMovement] = useState<Product>()
  const [notice, setNotice] = useState('')
  const result = useResource<Page<Product>>(queryPath('/products', { page, q, categoryId, lowStock: lowStock || null }), true)
  const categories = useResource<Page<Category>>('/categories?pageSize=100', true)

  return <section className="panel operation-panel">
    <div className="section-heading"><h2>Sản phẩm</h2>{manage && <button className="button-primary" type="button" onClick={() => setEdit({})}>Thêm sản phẩm</button>}</div>
    <form className="filter-bar" onSubmit={(event) => {
      event.preventDefault()
      const values = new FormData(event.currentTarget)
      setQ(formText(values, 'q')); setCategory(formText(values, 'categoryId')); setLowStock(values.get('lowStock') === 'on'); setPage(1)
    }}>
      <FormField label="Tìm sản phẩm" name="q" placeholder="Tên hoặc mã" />
      <SelectField label="Danh mục" name="categoryId"><option value="">Tất cả danh mục</option>{categories.data?.data.map((item) => <option key={item.id} value={item.id}>{item.name}</option>)}</SelectField>
      <label className="checkbox-label mb-2"><input name="lowStock" type="checkbox" /> Chỉ xem sắp hết</label>
      <button type="submit" className="button-secondary">Lọc kho</button>
    </form>
    <Feedback success={notice} />
    <ResourceNotice {...result} empty={result.data?.data.length === 0 ? 'Chưa có sản phẩm phù hợp.' : undefined} />
    {result.data && result.data.data.length > 0 && <div className="table-wrap"><table className="data-table">
      <thead><tr><th>Sản phẩm</th><th>Danh mục</th><th>Còn trong kho</th><th>Hạn gần nhất</th><th>Giá bán</th><th>Thao tác</th></tr></thead>
      <tbody>{result.data.data.map((item) => <tr key={item.id}>
        <td><strong>{item.name}</strong><small className="block muted">{item.code}</small></td><td>{item.categoryName}</td>
        <td>{item.stockQuantity}{item.lowStock && <span className="status-pill ml-2" data-status="OPEN">Sắp hết</span>}</td>
        <td>{displayDate(item.nearestExpiryOn)}</td><td>{displayMoney(item.priceVnd)}</td>
        <td><div className="line-actions">
          {stock && <button className="button-secondary" type="button" onClick={() => setMovement(item)}>Nhập / xuất</button>}
          {manage && <>
            <button className="button-secondary" type="button" onClick={() => setEdit({ item })}>Sửa</button>
            {item.isActive && <button className="button-secondary danger-text" type="button" onClick={() => setEdit({ item, remove: true })}>Xóa / ngừng</button>}
          </>}
          {!item.isActive && <Status value="DISABLED" />}
        </div></td>
      </tr>)}</tbody>
    </table></div>}
    {result.data && <Pager data={result.data} onPage={setPage} />}
    {edit && <ProductEditor {...edit} close={() => setEdit(undefined)} saved={() => { setEdit(undefined); result.reload(); setNotice('Đã cập nhật danh mục kho.') }} />}
    {movement && <MovementEditor item={movement} close={() => setMovement(undefined)} saved={() => { setMovement(undefined); result.reload(); setNotice('Đã cập nhật tồn kho.') }} />}
  </section>
}

function ProductEditor({ item, remove, close, saved }: { item?: Product; remove?: boolean; close: () => void; saved: () => void }) {
  const { session, setSession } = useSession()
  const action = useFormAction(() => setSession(null))
  const categories = useResource<Page<Category>>(remove ? null : '/categories?pageSize=100', true)
  const suppliers = useResource<Page<Supplier>>(remove ? null : '/suppliers?pageSize=100', true)

  function save(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (!session) return
    const form = new FormData(event.currentTarget)
    const body = {
      code: formText(form, 'code'), name: formText(form, 'name'), categoryId: formText(form, 'categoryId'), supplierId: formText(form, 'supplierId') || null,
      costVnd: formText(form, 'costVnd'), priceVnd: formText(form, 'priceVnd'), lowStockThreshold: Number(form.get('lowStockThreshold')), isActive: form.get('active') === 'on',
    }
    void action.submit(async () => {
      await mutate(session.accessToken, item ? `/products/${item.id}` : '/products', remove ? 'DELETE' : item ? 'PATCH' : 'POST', remove ? undefined : body)
      saved()
    })
  }

  return <Dialog title={remove ? 'Xóa hoặc ngừng bán' : item ? 'Sửa sản phẩm' : 'Thêm sản phẩm'} close={close} locked={action.submitting}>
    <form className="form-stack" onSubmit={save}>
      <Feedback error={action.error} />
      {remove ? <p>Ngừng lưu hành <strong>{item?.name}</strong> trong danh mục?</p> : <>
        <ResourceNotice {...categories} /><ResourceNotice {...suppliers} />
        <div className="field-grid">
          <FormField label="Mã sản phẩm" name="code" defaultValue={item?.code} required maxLength={48} />
          <FormField label="Tên sản phẩm" name="name" defaultValue={item?.name} required maxLength={160} />
          <SelectField key={categories.data ? 'categories-ready' : 'categories-loading'} label="Danh mục" name="categoryId" required defaultValue={item?.categoryId ?? ''}><option value="">Chọn danh mục</option>{categories.data?.data.map((row) => <option key={row.id} value={row.id}>{row.name}</option>)}</SelectField>
          <SelectField key={suppliers.data ? 'suppliers-ready' : 'suppliers-loading'} label="Nhà cung cấp" name="supplierId" defaultValue={item?.supplierId ?? ''}><option value="">Không chỉ định</option>{suppliers.data?.data.map((row) => <option key={row.id} value={row.id}>{row.name}</option>)}</SelectField>
          <FormField label="Giá nhập (₫)" name="costVnd" inputMode="numeric" pattern="[0-9]{1,19}" defaultValue={item?.costVnd ?? '0'} required />
          <FormField label="Giá bán (₫)" name="priceVnd" inputMode="numeric" pattern="[1-9][0-9]{0,18}" defaultValue={item?.priceVnd} required />
          <FormField label="Ngưỡng cảnh báo tồn" name="lowStockThreshold" type="number" min="0" defaultValue={item?.lowStockThreshold ?? 0} required />
        </div>
        <label className="checkbox-label"><input name="active" type="checkbox" defaultChecked={item?.isActive ?? true} /> Đang bán</label>
      </>}
      <button className="button-primary justify-self-start" type="submit" disabled={action.submitting}>{remove ? 'Xác nhận' : 'Lưu sản phẩm'}</button>
    </form>
  </Dialog>
}

function MovementEditor({ item, close, saved }: { item: Product; close: () => void; saved: () => void }) {
  const { session, setSession } = useSession()
  const action = useFormAction(() => setSession(null))
  const [type, setType] = useState('RECEIPT')
  const suppliers = useResource<Page<Supplier>>(type === 'RECEIPT' ? '/suppliers?pageSize=100' : null, true)

  function save(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (!session) return
    const form = new FormData(event.currentTarget)
    const body = { productId: item.id, type, quantity: Number(form.get('quantity')), reason: formText(form, 'reason'),
      ...(type === 'RECEIPT' ? { lotCode: formText(form, 'lotCode'), supplierId: formText(form, 'supplierId') || null, expiresOn: formText(form, 'expiresOn') || null, unitCostVnd: formText(form, 'unitCostVnd') } : {}) }
    void action.submit(async () => { await mutate(session.accessToken, '/inventory-transactions', 'POST', body); saved() })
  }

  return <Dialog title={`Nhập / xuất · ${item.name}`} close={close} locked={action.submitting}>
    <form className="form-stack" onSubmit={save}>
      <Feedback error={action.error} />
      <SelectField label="Loại giao dịch" value={type} onChange={(event) => setType(event.target.value)}><option value="RECEIPT">Nhập hàng</option><option value="ISSUE">Xuất hàng</option></SelectField>
      <div className="field-grid">
        <FormField label="Số lượng" name="quantity" type="number" min="1" required />
        <FormField label="Lý do" name="reason" maxLength={500} required />
        {type === 'RECEIPT' && <>
          <FormField label="Mã lô" name="lotCode" maxLength={48} required />
          <FormField label="Hạn sử dụng" name="expiresOn" type="date" />
          <FormField label="Giá nhập theo lô (₫)" name="unitCostVnd" inputMode="numeric" pattern="[0-9]{1,19}" defaultValue={item.costVnd} required />
          <SelectField key={suppliers.data ? 'suppliers-ready' : 'suppliers-loading'} label="Nhà cung cấp lô" name="supplierId" defaultValue={item.supplierId ?? ''}><option value="">Không chỉ định</option>{suppliers.data?.data.map((row) => <option key={row.id} value={row.id}>{row.name}</option>)}</SelectField>
        </>}
      </div>
      <button className="button-primary justify-self-start" disabled={action.submitting} type="submit">Xác nhận {type === 'RECEIPT' ? 'nhập' : 'xuất'} kho</button>
    </form>
  </Dialog>
}

function StockHistory({ changed }: { changed: () => void }) {
  const [page, setPage] = useState(1)
  const [productId, setProduct] = useState('')
  const [type, setType] = useState('')
  const [movement, setMovement] = useState<Product>()
  const products = useResource<Page<Product>>('/products?pageSize=100', true)
  const result = useResource<Page<StockEntry>>(queryPath('/inventory-transactions', { page, type, productId }), true)
  const selected = products.data?.data.find((row) => row.id === productId)

  return <section className="panel operation-panel">
    <div className="section-heading"><h2>Lịch sử kho theo lô</h2>
      {selected && <button className="button-primary" type="button" onClick={() => setMovement(selected)}>Nhập / xuất kho</button>}
    </div>
    <div className="filter-bar">
      <SelectField label="Sản phẩm" value={productId} onChange={(event) => { setProduct(event.target.value); setPage(1) }}><option value="">Tất cả sản phẩm</option>{products.data?.data.map((row) => <option key={row.id} value={row.id}>{row.name}</option>)}</SelectField>
      <SelectField label="Tác vụ" value={type} onChange={(event) => { setType(event.target.value); setPage(1) }}><option value="">Tất cả tác vụ</option><option value="RECEIPT">Nhập</option><option value="ISSUE">Xuất</option><option value="SALE">Bán</option></SelectField>
    </div>
    <ResourceNotice {...result} empty={result.data?.data.length === 0 ? 'Chưa có giao dịch kho phù hợp.' : undefined} />
    {result.data && result.data.data.length > 0 && <div className="table-wrap"><table className="data-table">
      <thead><tr><th>Ngày giờ</th><th>Sản phẩm / lô</th><th>Biến động</th><th>Hạn dùng</th><th>Lý do</th></tr></thead>
      <tbody>{result.data.data.map((row) => <tr key={row.id}><td>{formatClubTime(row.createdAt)}</td><td>{row.productName} · {row.lotCode}</td><td>{row.quantityDelta > 0 ? '+' : ''}{row.quantityDelta}</td><td>{displayDate(row.expiresOn)}</td><td>{row.reason || '—'}</td></tr>)}</tbody>
    </table></div>}
    {result.data && <Pager data={result.data} onPage={setPage} />}
    {movement && <MovementEditor item={movement} close={() => setMovement(undefined)} saved={() => { setMovement(undefined); result.reload(); products.reload(); changed() }} />}
  </section>
}
