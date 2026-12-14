import { describe, expect, it } from 'vitest'
import { createPaymentAttempts } from '../src/services/paymentAttempts'

const cash = { amountVnd: '100000', method: 'CASH', reference: null } as const
const changed = { ...cash, amountVnd: '200000' }

describe('Yêu cầu thu tiền đang chờ', () => {
  it('giữ nguyên payload và khóa sau timeout và khi mở lại hộp thu tiền', () => {
    const attempts = createPaymentAttempts(() => 'original-key')
    const first = attempts.begin('1', cash)

    attempts.fail('1', first.key, undefined)

    expect(attempts.get('1')).toEqual(first)
    expect(attempts.begin('1', changed)).toEqual({ key: 'original-key', payload: cash })
  })

  it('chỉ bỏ yêu cầu có cùng khóa và đã được xác nhận', () => {
    const attempts = createPaymentAttempts(() => 'original-key')
    attempts.begin('1', cash)

    attempts.clear('1', 'other-key')
    expect(attempts.get('1')).toBeDefined()
    attempts.clear('1', 'original-key')
    expect(attempts.get('1')).toBeUndefined()
  })

  it('bỏ lỗi 422 đã xác định và giữ lỗi 409 đến khi đối chiếu hóa đơn', () => {
    const attempts = createPaymentAttempts(() => 'original-key')
    attempts.begin('1', cash)
    attempts.fail('1', 'original-key', 409)
    expect(attempts.get('1')).toBeDefined()

    attempts.fail('1', 'original-key', 422)
    expect(attempts.get('1')).toBeUndefined()
  })
})
