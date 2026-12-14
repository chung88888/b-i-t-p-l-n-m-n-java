import { useState } from 'react'

type CartItem = { id: string; name: string; priceVnd: string }
export type CartLine<T> = T & { quantity: number }

export function useCart<T extends CartItem>() {
  const [lines, setLines] = useState<CartLine<T>[]>([])

  function add(item: T, limit: number) {
    setLines((current) => {
      const line = current.find((line) => line.id === item.id)
      if (line) return current.map((row) => row.id === item.id ? { ...row, quantity: Math.min(row.quantity + 1, limit) } : row)
      return limit > 0 ? [...current, { ...item, quantity: 1 }] : current
    })
  }

  function change(id: string, quantity: number, limit: number) {
    setLines((current) => quantity < 1
      ? current.filter((row) => row.id !== id)
      : current.map((row) => row.id === id ? { ...row, quantity: Math.min(quantity, limit) } : row))
  }

  return { lines, add, change, clear: () => setLines([]) }
}
