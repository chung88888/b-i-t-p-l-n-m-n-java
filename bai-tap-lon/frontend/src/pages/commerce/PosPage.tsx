import { ShoppingBasket } from 'lucide-react'
import { useState, type FormEvent } from 'react'
import { FormField } from '../../components/FormField'
import { Feedback, formText, PageHeader, Pager, ResourceNotice, SelectField } from '../../components/Operations'
import { useSession } from '../../contexts/SessionContext'
import { displayMoney } from '../../services/clubTime'
import type { Order, Product } from '../../services/commerceTypes'
import { mutate, queryPath, useResource, type Page } from '../../services/coreApi'
import type { Member } from '../../services/coreTypes'
import { useFormAction } from '../auth/useFormAction'
import { CartContents } from './CartContents'
import { OrderDetails, OrderManagement } from './OrderManagement'
import { useCart } from './useCart'

export function PosPage() {
  const { session, setSession } = useSession()
  const action = useFormAction(() => setSession(null))
  const [page, setPage] = useState(1)
  const [q, setQ] = useState('')
  const [peopleQuery, setPeopleQuery] = useState('')
  const [selected, setSelected] = useState<Order>()
  const [revision, setRevision] = useState(0)
  const cart = useCart<Product>()
  const list = useResource<Page<Product>>(queryPath('/products', { isActive: true, page, q }), true)
  const people = useResource<Page<Member>>(peopleQuery.trim() ? queryPath('/members', { status: 'ACTIVE', q: peopleQuery }) : null, true)
  const limit = (product: Product) => product.stockQuantity

  function create(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (!session || !cart.lines.length) return
    const values = new FormData(event.currentTarget)
    const body = { memberId: formText(values, 'memberId') || null, items: cart.lines.map((row) => ({ productId: row.id, quantity: row.quantity })) }
    void action.submit(async () => {
      const order = await mutate<Order>(session.accessToken, '/pos-orders', 'POST', body)
      cart.clear()
      setSelected(order)
      setRevision((value) => value + 1)
    })
  }

  function updateOrder() {
    list.reload()
    setRevision((value) => value + 1)
  }

  return <>
    <PageHeader title="Bán hàng tại quầy" description="Chọn sản phẩm, lập đơn và xác nhận thanh toán trên hóa đơn." />
    <div className="commerce-layout">
      <section className="panel operation-panel">
        <div className="section-heading"><h2>Danh mục bán lẻ</h2></div>
        <form className="filter-bar" onSubmit={(event) => { event.preventDefault(); setQ(formText(new FormData(event.currentTarget), 'q')); setPage(1) }}>
          <FormField label="Tìm sản phẩm" name="q" placeholder="Tên hoặc mã" />
          <button type="submit" className="button-secondary">Tìm</button>
        </form>
        <ResourceNotice {...list} empty={list.data?.data.length === 0 ? 'Chưa có sản phẩm phù hợp.' : undefined} />
        {list.data?.data.map((item) => <article className="membership-row" key={item.id}>
          <div><h3>{item.name}</h3><p>{item.code} · {item.stockQuantity} còn lại</p></div>
          <div className="line-actions"><strong>{displayMoney(item.priceVnd)}</strong>
            <button className="button-secondary" type="button" disabled={(cart.lines.find((row) => row.id === item.id)?.quantity ?? 0) >= limit(item)} onClick={() => cart.add(item, limit(item))}>Thêm</button>
          </div>
        </article>)}
        {list.data && <Pager data={list.data} onPage={setPage} />}
      </section>
      <aside className="panel operation-panel commerce-cart">
        <div className="section-heading"><h2><ShoppingBasket size={20} /> Giỏ bán lẻ</h2></div>
        <CartContents lines={cart.lines} maximum={limit} change={cart.change} />
        <form className="form-stack" onSubmit={create}>
          <Feedback error={action.error} />
          <FormField label="Tìm hội viên (tùy chọn)" value={peopleQuery} onChange={(event) => setPeopleQuery(event.target.value)} />
          {peopleQuery.trim() && <SelectField label="Hội viên mua hàng" name="memberId"><option value="">Khách tại quầy</option>{people.data?.data.map((item) => <option key={item.id} value={item.id}>{item.fullName} · {item.code}</option>)}</SelectField>}
          <button className="button-primary" type="submit" disabled={action.submitting || !cart.lines.length}>{action.submitting ? 'Đang lập đơn…' : 'Lập đơn bán lẻ'}</button>
        </form>
      </aside>
    </div>
    <div className="mt-5"><OrderManagement key={revision} kind="pos" embedded /></div>
    {selected && <OrderDetails orderId={selected.id} kind="pos" close={() => setSelected(undefined)} updated={updateOrder} />}
  </>
}
