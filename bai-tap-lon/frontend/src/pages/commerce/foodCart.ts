import type { AuthSession } from '../../services/auth'
import type { FoodItem } from '../../services/commerceTypes'
import type { CartLine } from './useCart'

type Snapshot = { lines: CartLine<FoodItem>[]; checkingOut: boolean }

export const foodLimit = (item: FoodItem) => item.isAvailable ? Math.min(item.stockQuantity ?? 99, 99) : 0

function createFoodCart() {
  let snapshot: Snapshot = { lines: [], checkingOut: false }
  const listeners = new Set<() => void>()

  function publish(value: Snapshot) {
    snapshot = value
    for (const listener of listeners) listener()
  }

  return {
    getSnapshot: () => snapshot,
    subscribe(listener: () => void) {
      listeners.add(listener)
      return () => { listeners.delete(listener) }
    },
    add(item: FoodItem) {
      if (snapshot.checkingOut) return false
      const existing = snapshot.lines.find((line) => line.id === item.id)
      if ((existing?.quantity ?? 0) >= foodLimit(item)) return false
      const lines = existing
        ? snapshot.lines.map((line) => line.id === item.id ? { ...item, quantity: line.quantity + 1 } : line)
        : [...snapshot.lines, { ...item, quantity: 1 }]
      publish({ ...snapshot, lines })
      return true
    },
    change(id: string, quantity: number, limit: number) {
      if (snapshot.checkingOut) return
      const count = Math.min(quantity, limit)
      const lines = count > 0
        ? snapshot.lines.map((line) => line.id === id ? { ...line, quantity: count } : line)
        : snapshot.lines.filter((line) => line.id !== id)
      publish({ ...snapshot, lines })
    },
    beginCheckout() {
      if (snapshot.checkingOut || snapshot.lines.length === 0) return undefined
      publish({ ...snapshot, checkingOut: true })
      return snapshot.lines
    },
    endCheckout(success: boolean) {
      publish({ lines: success ? [] : snapshot.lines, checkingOut: false })
    },
  }
}

const carts = new WeakMap<AuthSession, ReturnType<typeof createFoodCart>>()

export function foodCartFor(session: AuthSession) {
  let cart = carts.get(session)
  if (!cart) {
    cart = createFoodCart()
    carts.set(session, cart)
  }
  return cart
}

export type FoodCart = ReturnType<typeof foodCartFor>
