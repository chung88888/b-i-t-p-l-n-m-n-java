import { useState, type FormEvent } from 'react'
import { useOutletContext } from 'react-router-dom'
import { FormField } from '../../components/FormField'
import { Dialog, Feedback, formText, PageHeader, Pager, ResourceNotice, SelectField, Status } from '../../components/Operations'
import { useSession } from '../../contexts/SessionContext'
import { canOperate } from '../../routes/coreAccess'
import type { UserSummary } from '../../services/auth'
import { displayMoney, formatClubTime } from '../../services/clubTime'
import { nextFoodStatus } from '../../services/commerceMath'
import type { Order } from '../../services/commerceTypes'
import { mutate, queryPath, useResource, type Page } from '../../services/coreApi'
import { useFormAction } from '../auth/useFormAction'
import { PaymentDialog } from '../membership/PaymentDialog'
import { FoodOrderProgress } from './FoodOrderProgress'
import './foodStore.css'

const statusNames: Record<string, string> = {
  PENDING: 'Chờ thanh toán', CONFIRMED: 'Đã xác nhận', PREPARING: 'Đang chuẩn bị', READY: 'Sẵn sàng', COMPLETED: 'Hoàn thành', CANCELLED: 'Đã hủy',
}

export function OrderManagement({ kind, own = false, embedded = false, memberId }: { kind: 'food' | 'pos'; own?: boolean; embedded?: boolean; memberId?: string }) {
  const profile = useOutletContext<UserSummary>()
  const [page, setPage] = useState(1)
  const [filter, setFilter] = useState('')
  const [selected, setSelected] = useState<Order>()
  const endpoint = kind === 'food' ? '/food-orders' : '/pos-orders'
  const scopedMember = memberId ?? (own ? profile.memberId : undefined)
  const listPath = kind === 'food' && scopedMember ? `/members/${scopedMember}/food-orders` : endpoint
  const result = useResource<Page<Order>>(queryPath(listPath, { page, status: filter }), true)
  const statuses = kind === 'food' ? Object.keys(statusNames) : ['PENDING', 'COMPLETED', 'CANCELLED']

  return <>
    {!embedded && <PageHeader title={kind === 'food' ? own ? 'Đơn đồ ăn của tôi' : 'Đơn đồ ăn tại quầy' : 'Hóa đơn bán lẻ'} description={own ? 'Theo dõi giờ nhận món và trạng thái phục vụ.' : 'Kiểm tra đơn, hóa đơn và trạng thái theo thời gian thực.'} />}
    <section className="panel operation-panel">
      {embedded && <div className="section-heading"><h2>{kind === 'food' ? 'Lịch sử đặt đồ ăn' : 'Lịch sử bán lẻ'}</h2></div>}
      <div className="filter-bar">
        <SelectField label="Trạng thái đơn" value={filter} onChange={(event) => { setFilter(event.target.value); setPage(1) }}>
          <option value="">Tất cả trạng thái</option>{statuses.map((status) => <option key={status} value={status}>{statusNames[status]}</option>)}
        </SelectField>
      </div>
      <ResourceNotice {...result} empty={result.data?.data.length === 0 ? 'Chưa có đơn phù hợp.' : undefined} />
      {result.data?.data.map((order) => <article className="membership-row" key={order.id}>
        <div><h3>{order.code ?? order.orderNo}</h3><p>{order.memberName ?? (own ? profile.fullName : 'Khách tại quầy')} · {formatClubTime(order.pickupAt ?? order.createdAt)}</p></div>
        <div className="line-actions"><strong>{displayMoney(order.totalVnd)}</strong><Status value={order.status} />
          <button className="button-secondary" type="button" onClick={() => setSelected(order)}>Xem đơn</button>
        </div>
      </article>)}
      {result.data && <Pager data={result.data} onPage={setPage} />}
    </section>
    {selected && <OrderDetails orderId={selected.id} kind={kind} own={own} close={() => setSelected(undefined)} updated={result.reload} />}
  </>
}

export function OrderDetails({ orderId, kind, own = false, close, updated }: { orderId: string; kind: 'food' | 'pos'; own?: boolean; close: () => void; updated: () => void }) {
  const profile = useOutletContext<UserSummary>()
  const { session, setSession } = useSession()
  const endpoint = kind === 'food' ? '/food-orders' : '/pos-orders'
  const path = `${endpoint}/${orderId}`
  const result = useResource<Order>(path)
  const action = useFormAction(() => setSession(null))
  const [payment, setPayment] = useState(false)
  const [cancel, setCancel] = useState(false)
  const [success, setSuccess] = useState('')
  const order = result.data
  const next = order && kind === 'food' ? nextFoodStatus(order.status) : undefined

  function refresh(message = '') {
    setSuccess(message)
    result.reload()
    updated()
  }

  function update(event: FormEvent<HTMLFormElement>, cancelOrder: boolean) {
    event.preventDefault()
    if (!session) return
    const reason = formText(new FormData(event.currentTarget), 'reason')
    void action.submit(async () => {
      await mutate(session.accessToken, `${path}/${cancelOrder ? 'cancellations' : 'status-transitions'}`, 'POST',
        cancelOrder ? { reason } : { toStatus: next, reason: reason || null })
      setCancel(false)
      refresh(cancelOrder ? 'Đã hủy đơn.' : 'Đã cập nhật trạng thái đơn.')
    })
  }

  if (order?.invoice && payment) return <PaymentDialog fullAmount invoice={order.invoice} close={() => setPayment(false)} saved={(message) => { setPayment(false); refresh(message) }} />

  return (
    <Dialog title={order ? `Đơn ${order.code ?? order.orderNo}` : 'Chi tiết đơn'} close={close}>
      <div className="form-stack">
        <ResourceNotice {...result} />
        <Feedback success={success} error={action.error} />
        {order && <>
          <div className="line-actions"><Status value={order.status} /> <strong>{displayMoney(order.totalVnd)}</strong>
            {own && !['COMPLETED', 'CANCELLED'].includes(order.status) && <button type="button" className="button-secondary" onClick={() => refresh()}>Cập nhật trạng thái</button>}
          </div>
          {kind === 'food' && own && <FoodOrderProgress status={order.status} />}
          {order.pickupAt && <p>Nhận tại quầy lúc <strong>{formatClubTime(order.pickupAt)}</strong>.</p>}
          <ul className="cart-lines">{order.items.map((item) => <li key={item.id}>
            <span>{item.foodName ?? item.productName} × {item.quantity}</span><strong>{displayMoney(item.lineTotalVnd ?? (BigInt(item.unitPriceVnd) * BigInt(item.quantity)).toString())}</strong>
          </li>)}</ul>
          {kind === 'food' && order.totalCalories != null && <p className="muted">{order.totalCalories} kcal · {order.totalProteinG} g protein · {order.totalCarbohydrateG} g carb · {order.totalFatG} g chất béo</p>}
          {order.invoice && <p>Hóa đơn {order.invoice.code} · Còn phải thu <strong>{displayMoney(order.invoice.balanceVnd)}</strong></p>}
          {order.status === 'PENDING' && <>
            {own && <p className="muted">Vui lòng thanh toán tại quầy để bếp xác nhận đơn.</p>}
            <div className="line-actions">
              {!own && order.invoice && canOperate(profile, 'PAYMENTS_CONFIRM') && <button className="button-primary" type="button" onClick={() => setPayment(true)}>Thu tiền</button>}
              {!cancel && <button className="button-secondary danger-text" type="button" onClick={() => setCancel(true)}>Hủy đơn</button>}
            </div>
          </>}
          {cancel && <form className="form-stack" onSubmit={(event) => update(event, true)}>
            <FormField label="Lý do hủy" name="reason" maxLength={500} required />
            <button type="submit" className="button-primary justify-self-start" disabled={action.submitting}>Xác nhận hủy đơn</button>
          </form>}
          {!own && next && <form className="line-actions" onSubmit={(event) => update(event, false)}>
            <button type="submit" className="button-primary" disabled={action.submitting}>Chuyển sang {statusNames[next].toLowerCase()}</button>
          </form>}
        </>}
      </div>
    </Dialog>
  )
}
