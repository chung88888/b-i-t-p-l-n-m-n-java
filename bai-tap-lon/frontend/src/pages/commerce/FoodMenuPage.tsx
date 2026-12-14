import { ArrowRight, Clock3, Plus, Search, ShoppingBasket } from 'lucide-react'
import { useEffect, useState, useSyncExternalStore, type FormEvent } from 'react'
import { Link } from 'react-router-dom'
import { FormField } from '../../components/FormField'
import { Dialog, formText, Pager, ResourceNotice } from '../../components/Operations'
import { useSession } from '../../contexts/SessionContext'
import type { AuthSession } from '../../services/auth'
import { displayMoney } from '../../services/clubTime'
import { cartTotal } from '../../services/commerceMath'
import type { Category, FoodItem, Order } from '../../services/commerceTypes'
import { queryPath, useResource, type Page } from '../../services/coreApi'
import { FoodCheckout } from './FoodCheckout'
import { FoodMacros, FoodPhoto } from './FoodVisuals'
import { OrderDetails } from './OrderManagement'
import { foodCartFor, foodLimit } from './foodCart'
import './foodStore.css'

export { FoodMacros, FoodPhoto } from './FoodVisuals'

export function FoodMenuPage() {
  const { session } = useSession()
  return session && <FoodMenu session={session} />
}

function FoodMenu({ session }: { session: AuthSession }) {
  const cart = foodCartFor(session)
  const snapshot = useSyncExternalStore(cart.subscribe, cart.getSnapshot)
  const [page, setPage] = useState(1)
  const [category, setCategory] = useState('')
  const [search, setSearch] = useState('')
  const [q, setQ] = useState('')
  const [filters, setFilters] = useState({ minCalories: '', maxCalories: '' })
  const [filterError, setFilterError] = useState('')
  const [filterReset, setFilterReset] = useState(0)
  const [detail, setDetail] = useState<FoodItem>()
  const [placed, setPlaced] = useState<Order>()
  const [notice, setNotice] = useState('')

  const categories = useResource<Page<Category>>('/food-categories?pageSize=100', true)
  const menu = useResource<Page<FoodItem>>(queryPath('/food-items', { page, q, categoryId: category, available: true, ...filters }), true)
  const servings = snapshot.lines.reduce((count, item) => count + item.quantity, 0)
  const quantities = new Map(snapshot.lines.map((line) => [line.id, line.quantity]))
  const narrowed = Boolean(q || category || filters.minCalories || filters.maxCalories)

  useEffect(() => {
    if (search.trim() === q) return
    const timer = window.setTimeout(() => { setQ(search.trim()); setPage(1) }, 240)
    return () => window.clearTimeout(timer)
  }, [search, q])

  useEffect(() => {
    if (!notice) return
    const timer = window.setTimeout(() => setNotice(''), 3200)
    return () => window.clearTimeout(timer)
  }, [notice])

  function applyFilters(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const form = new FormData(event.currentTarget)
    const minCalories = formText(form, 'minCalories')
    const maxCalories = formText(form, 'maxCalories')
    if (minCalories && maxCalories && Number(minCalories) > Number(maxCalories)) {
      setFilterError('Mức calo thấp nhất phải nhỏ hơn hoặc bằng mức cao nhất.')
      return
    }
    setFilterError('')
    setQ(search.trim())
    setFilters({ minCalories, maxCalories })
    setPage(1)
  }

  function clearFilters() {
    setSearch('')
    setQ('')
    setCategory('')
    setFilters({ minCalories: '', maxCalories: '' })
    setFilterError('')
    setFilterReset((value) => value + 1)
    setPage(1)
  }

  function add(item: FoodItem) {
    if (cart.add(item)) {
      const quantity = cart.getSnapshot().lines.find((line) => line.id === item.id)?.quantity
      setNotice(`Giỏ có ${quantity} phần ${item.name}.`)
    }
  }

  function placedOrder(order: Order) {
    setPlaced(order)
    setNotice('Đã đặt món. Thanh toán và nhận món tại quầy FITZONE.')
    menu.reload()
  }

  return <div className="food-store">
    <header className="menu-hero food-store-hero">
      <div className="food-hero-copy">
        <h1>Thực đơn FITZONE</h1>
        <p>Chọn món theo khẩu vị và nhu cầu dinh dưỡng. Đặt trước, nhận tại quầy sau buổi tập.</p>
        <div className="line-actions">
          <a className="button-primary" href="#tim-mon">Chọn món <ArrowRight size={16} aria-hidden="true" /></a>
          <Link className="button-secondary" to="/hoi-vien/don-do-an">Đơn đồ ăn của tôi</Link>
        </div>
      </div>
    </header>
    <div className="food-store-layout">
      <section className="food-results" id="tim-mon" aria-labelledby="food-results-heading">
        <header className="food-section-heading">
          <div><h2 id="food-results-heading">Chọn món</h2>{menu.data && <p aria-live="polite">{menu.data.pagination.totalItems} món</p>}</div>
          {narrowed && <button className="text-link" type="button" onClick={clearFilters}>Bỏ bộ lọc</button>}
        </header>
        <form className="food-filters" key={filterReset} onSubmit={applyFilters}>
          <FormField label="Tìm món" type="search" name="q" placeholder="Nhập tên hoặc mã món" value={search} onChange={(event) => setSearch(event.target.value)} />
          <FormField label="Calo từ" name="minCalories" type="number" inputMode="numeric" min={0} defaultValue={filters.minCalories} />
          <FormField label="Calo đến" name="maxCalories" type="number" inputMode="numeric" min={0} defaultValue={filters.maxCalories} />
          <button type="submit" className="button-secondary"><Search size={16} aria-hidden="true" /> Lọc món</button>
        </form>
        {filterError && <p className="notice mb-3" role="alert">{filterError}</p>}
        <div className="menu-categories food-category-tabs" aria-label="Nhóm món">
          <button className="button-secondary" type="button" aria-pressed={category === ''} onClick={() => { setCategory(''); setPage(1) }}>Tất cả</button>
          {categories.data?.data.filter((item) => item.isActive).map((item) => <button key={item.id} className="button-secondary" type="button" aria-pressed={category === item.id} onClick={() => { setCategory(item.id); setPage(1) }}>{item.name}</button>)}
        </div>
        <ResourceNotice {...categories} />
        <ResourceNotice {...menu} empty={menu.data?.data.length === 0 ? 'Không có món đáp ứng bộ lọc.' : undefined} />
        <div className="food-grid food-store-grid">
          {menu.data?.data.map((item, index) => {
            const quantity = quantities.get(item.id) ?? 0
            const disabled = snapshot.checkingOut || quantity >= foodLimit(item)
            return <article className="panel food-card food-store-card" key={item.id}>
              <button className="food-card-image" type="button" aria-label={`Xem ảnh và chi tiết ${item.name}`} onClick={() => setDetail(item)}>
                <FoodPhoto item={item} eager={index < 2} />
              </button>
              <div className="food-card-body">
                <h3><button type="button" className="food-title" onClick={() => setDetail(item)}>{item.name}</button></h3>
                {item.description && <p>{item.description}</p>}
                <FoodMacros values={item} />
                <div className="line-actions food-card-footer">
                  <strong>{displayMoney(item.priceVnd)}</strong>
                  <button className="button-primary" type="button" aria-label={`Thêm ${item.name} vào giỏ`} disabled={disabled} onClick={() => add(item)}>
                    <Plus size={16} aria-hidden="true" /> {disabled && !snapshot.checkingOut ? 'Đã đủ' : 'Thêm'}
                  </button>
                </div>
              </div>
            </article>
          })}
        </div>
        {menu.data && <Pager data={menu.data} onPage={setPage} />}
      </section>
      <FoodCheckout session={session} cart={cart} snapshot={snapshot} placed={placedOrder} />
    </div>
    <div className="food-store-feedback" aria-live="polite">{notice && <p className="notice notice-success">{notice}</p>}</div>
    {servings > 0 && <a className="food-cart-cta" href="#gio-mon" aria-label={`Xem giỏ món: ${servings} phần`}>
      <ShoppingBasket size={21} aria-hidden="true" /> <span>Giỏ món · {servings} phần</span><strong>{displayMoney(cartTotal(snapshot.lines))}</strong>
    </a>}
    {detail && <Dialog title={detail.name} close={() => setDetail(undefined)}>
      <div className="form-stack food-detail">
        <FoodPhoto item={detail} eager />
        {detail.description && <p>{detail.description}</p>}
        <FoodMacros values={detail} detailed />
        <p className="nutrition-note">Dinh dưỡng tham khảo theo khẩu phần.</p>
        <div className="line-actions">
          <button className="button-primary" type="button" disabled={snapshot.checkingOut || (quantities.get(detail.id) ?? 0) >= foodLimit(detail)} onClick={() => { add(detail); setDetail(undefined) }}>Thêm vào giỏ · {displayMoney(detail.priceVnd)}</button>
          <span className="food-counter-note"><Clock3 size={16} aria-hidden="true" /> Nhận tại quầy</span>
        </div>
      </div>
    </Dialog>}
    {placed && <OrderDetails kind="food" own orderId={placed.id} close={() => setPlaced(undefined)} updated={menu.reload} />}
  </div>
}
