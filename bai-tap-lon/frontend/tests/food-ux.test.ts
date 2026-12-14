import { describe, expect, it } from 'vitest'
import type { AuthSession } from '../src/services/auth'
import type { FoodItem } from '../src/services/commerceTypes'
import { foodCartFor } from '../src/pages/commerce/foodCart'
import { validatePickup } from '../src/pages/commerce/foodPickup'

function login(id: string): AuthSession {
  return { accessToken: `session-${id}`, expiresAt: '2026-12-14T00:00:00Z', user: {
    id, fullName: 'Hội viên', email: 'member@example.com', roles: ['MEMBER'], memberId: id, trainerId: null, permissions: [],
  } }
}

const oats: FoodItem = {
  id: '9', code: 'FOOD-OATS', name: 'Yến mạch', priceVnd: '65000', calories: 338, proteinG: 15,
  carbohydrateG: 49, fatG: 10, categoryIds: [], isAvailable: true, tracksStock: true, stockQuantity: 3,
}

describe('Giỏ theo phiên', () => {
  it('giữ món khi mở lại nhưng tách tài khoản và phiên đăng nhập mới', () => {
    const session = login('1')
    foodCartFor(session).add(oats)
    expect(foodCartFor(session).getSnapshot().lines[0].quantity).toBe(1)
    expect(foodCartFor(login('2')).getSnapshot().lines).toEqual([])
    expect(foodCartFor(login('1')).getSnapshot().lines).toEqual([])
  })

  it('giữ đúng giới hạn tồn và chặn hai lần gửi đồng thời', () => {
    const cart = foodCartFor(login('1'))
    for (let n = 0; n < 5; n++) cart.add(oats)
    expect(cart.getSnapshot().lines[0].quantity).toBe(3)
    expect(cart.beginCheckout()?.[0].quantity).toBe(3)
    expect(cart.beginCheckout()).toBeUndefined()
    cart.endCheckout(false)
    expect(cart.getSnapshot().lines[0].quantity).toBe(3)
    cart.beginCheckout()
    cart.endCheckout(true)
    expect(cart.getSnapshot().lines).toEqual([])
  })
})

describe('Giờ nhận món', () => {
  const now = Date.parse('2026-12-13T00:15:00Z')
  const windows = [{ weekday: 7, opensAt: '08:00', closesAt: '16:00' }]

  it('từ chối giờ đã qua và ngày không tồn tại', () => {
    expect(validatePickup('2026-12-13T07:15', windows, now)).toContain('tương lai')
    expect(validatePickup('2026-02-30T12:00', windows, now)).toContain('hợp lệ')
    expect(validatePickup('9999-01-01T12:00', windows, now)).toContain('hợp lệ')
  })

  it('cho phép đúng giờ mở và từ chối giờ đóng hoặc ngày khác', () => {
    expect(validatePickup('2026-12-13T08:00', windows, now)).toBeUndefined()
    expect(validatePickup('2026-12-13T16:00', windows, now)).toContain('mở cửa')
    expect(validatePickup('2026-12-14T12:00', windows, now)).toContain('mở cửa')
  })
})
