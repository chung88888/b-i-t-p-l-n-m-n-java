import { Minus, Plus, Trash2 } from 'lucide-react'
import { displayMoney } from '../../services/clubTime'
import { cartTotal } from '../../services/commerceMath'
import type { CartLine } from './useCart'

type Item = { id: string; name: string; priceVnd: string }
export function CartContents<T extends Item>({ lines, maximum, change }: {
  lines: CartLine<T>[]; maximum: (item: T) => number; change: (id: string, quantity: number, limit: number) => void
}) {
  if (lines.length === 0) return <p className="resource-message">Chưa có món hoặc sản phẩm trong giỏ.</p>

  return <>
    <ul className="cart-lines">
      {lines.map((line) => <li key={line.id}>
        <div><strong>{line.name}</strong><p>{displayMoney(line.priceVnd)}</p></div>
        <div className="quantity-control">
          <button type="button" aria-label={`Giảm ${line.name}`} onClick={() => change(line.id, line.quantity - 1, maximum(line))}><Minus size={15} /></button>
          <span aria-label="Số lượng">{line.quantity}</span>
          <button type="button" aria-label={`Tăng ${line.name}`} disabled={line.quantity >= maximum(line)} onClick={() => change(line.id, line.quantity + 1, maximum(line))}><Plus size={15} /></button>
          <button type="button" aria-label={`Bỏ ${line.name}`} onClick={() => change(line.id, 0, maximum(line))}><Trash2 size={15} /></button>
        </div>
      </li>)}
    </ul>
    <p className="cart-total"><span>Tổng tiền</span><strong>{displayMoney(cartTotal(lines))}</strong></p>
  </>
}
