import { Clock3, ShoppingBasket } from 'lucide-react'
import { useState, type FormEvent } from 'react'
import { Link } from 'react-router-dom'
import { FormField } from '../../components/FormField'
import { Feedback } from '../../components/Operations'
import { useSession } from '../../contexts/SessionContext'
import { toRequestError, type AuthSession } from '../../services/auth'
import { clubInputTime, toClubInstant } from '../../services/clubTime'
import { macroTotals } from '../../services/commerceMath'
import type { Order } from '../../services/commerceTypes'
import { mutate, useResource } from '../../services/coreApi'
import type { AccessWindow } from '../../services/coreTypes'
import { useFormAction } from '../auth/useFormAction'
import { CartContents } from './CartContents'
import { FoodMacros } from './FoodVisuals'
import { foodLimit, type FoodCart } from './foodCart'
import { pickupWindows, validatePickup } from './foodPickup'

type Props = {
  session: AuthSession
  cart: FoodCart
  snapshot: ReturnType<FoodCart['getSnapshot']>
  placed: (order: Order) => void
}

export function FoodCheckout({ session, cart, snapshot, placed }: Props) {
  const { setSession } = useSession()
  const action = useFormAction(() => setSession(null))
  const club = useResource<{ openingHours: AccessWindow[] }>('/settings/club')
  const [pickupAt, setPickupAt] = useState('')
  const [pickupError, setPickupError] = useState('')
  const [confirmResult, setConfirmResult] = useState(false)
  const count = snapshot.lines.reduce((sum, item) => sum + item.quantity, 0)
  const windows = pickupAt && club.data ? pickupWindows(pickupAt, club.data.openingHours) : null
  const hint = windows
    ? windows.length ? `Nhận tại quầy từ ${windows.map((window) => `${window.opensAt} – ${window.closesAt}`).join(', ')}.` : 'Quầy đóng cửa ngày đã chọn.'
    : 'Chọn giờ nhận tại quầy theo giờ Việt Nam.'

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const error = validatePickup(pickupAt, club.data?.openingHours)
    setPickupError(error ?? '')
    if (error) return

    const lines = cart.beginCheckout()
    if (!lines) return
    setConfirmResult(false)
    void action.submit(async () => {
      try {
        const order = await mutate<Order>(session.accessToken, '/food-orders', 'POST', {
          memberId: session.user.memberId,
          pickupAt: toClubInstant(pickupAt),
          items: lines.map((row) => ({ foodItemId: row.id, quantity: row.quantity })),
        })
        cart.endCheckout(true)
        setPickupAt('')
        placed(order)
      } catch (reason) {
        cart.endCheckout(false)
        const failure = toRequestError(reason)
        setConfirmResult(!failure.status || failure.status >= 500)
        throw reason
      }
    })
  }

  return <aside className="panel operation-panel commerce-cart food-checkout" id="gio-mon" tabIndex={-1} aria-labelledby="food-checkout-title">
    <header className="food-checkout-heading">
      <span className="food-checkout-icon"><ShoppingBasket size={21} aria-hidden="true" /></span>
      <div><h2 id="food-checkout-title">Giỏ món ăn</h2>{count > 0 && <p>{count} phần</p>}</div>
    </header>
    {count === 0 ? <div className="food-empty-cart"><p>Giỏ hàng của bạn đang trống.</p><a href="#tim-mon" className="button-secondary">Chọn món</a></div> : <>
      <fieldset disabled={snapshot.checkingOut} aria-label="Món trong giỏ"><CartContents lines={snapshot.lines} maximum={foodLimit} change={cart.change} /></fieldset>
      <FoodMacros values={macroTotals(snapshot.lines)} detailed />
      <p className="nutrition-note">Dinh dưỡng tham khảo, tính theo số phần trong giỏ.</p>
      <form className="form-stack food-checkout-form" onSubmit={submit}>
        <Feedback error={action.error} />
        {confirmResult && <p className="notice">Kiểm tra <Link to="/hoi-vien/don-do-an" className="text-link">đơn đồ ăn của bạn</Link> trước khi gửi lại.</p>}
        <FormField label="Giờ nhận món (giờ Việt Nam)" name="pickupAt" type="datetime-local"
          min={clubInputTime(new Date().toISOString())} max="9998-12-31T23:59" required value={pickupAt} onChange={(event) => { setPickupAt(event.target.value); setPickupError('') }} hint={hint} error={pickupError} />
        <p className="food-pickup-note"><Clock3 size={16} aria-hidden="true" /> Thanh toán và nhận món tại quầy FITZONE.</p>
        <button className="button-primary" type="submit" disabled={snapshot.checkingOut || club.loading}>{snapshot.checkingOut ? 'Đang đặt…' : 'Đặt món · trả tại quầy'}</button>
      </form>
    </>}
  </aside>
}
