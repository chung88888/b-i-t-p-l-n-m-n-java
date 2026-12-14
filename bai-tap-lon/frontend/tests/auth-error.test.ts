import { describe, expect, it } from 'vitest'
import { isSessionUnauthorized, toRequestError } from '../src/services/auth'

describe('Xử lý lỗi khi đã đăng nhập', () => {
  it('phát hiện phiên bị từ chối từ mã UNAUTHORIZED', () => {
    const error = toRequestError({
      isAxiosError: true,
      response: { status: 401, data: { error: { code: 'UNAUTHORIZED', message: 'Phiên đăng nhập không hợp lệ.' } } },
    })
    expect(isSessionUnauthorized(error)).toBe(true)
  })

  it('giữ lỗi mật khẩu sai để biểu mẫu hiển thị', () => {
    const error = toRequestError({
      isAxiosError: true,
      response: { status: 401, data: { error: { code: 'INVALID_CREDENTIALS', message: 'Email hoặc mật khẩu không đúng.' } } },
    })
    expect(isSessionUnauthorized(error)).toBe(false)
    expect(error.message).toBe('Email hoặc mật khẩu không đúng.')
  })
})
