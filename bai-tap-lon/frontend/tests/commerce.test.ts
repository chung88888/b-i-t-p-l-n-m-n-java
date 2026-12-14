import { describe, expect, it } from 'vitest'
import { cartTotal, macroTotals, nextFoodStatus } from '../src/services/commerceMath'

describe('Giỏ hàng và theo dõi món', () => {
  it('tính tiền VND chính xác ngoài giới hạn số nguyên JavaScript', () => {
    expect(cartTotal([{ priceVnd: '9007199254740993', quantity: 2 }])).toBe('18014398509481986')
  })
  it('cộng dinh dưỡng theo từng phần', () => {
    expect(macroTotals([
      { calories: 210, proteinG: 5.2, carbohydrateG: 40, fatG: 2, quantity: 2 },
      { calories: 60, proteinG: 1.1, carbohydrateG: 2, fatG: 0, quantity: 1 },
    ])).toEqual({ calories: 480, proteinG: 11.5, carbohydrateG: 82, fatG: 4 })
  })
  it('chỉ cho bếp chuyển bước ngay sau trạng thái hiện tại', () => {
    expect(nextFoodStatus('PENDING')).toBeUndefined()
    expect(nextFoodStatus('CONFIRMED')).toBe('PREPARING')
    expect(nextFoodStatus('PREPARING')).toBe('READY')
    expect(nextFoodStatus('READY')).toBe('COMPLETED')
  })
})
