import axios from 'axios'

export type Role = 'ADMIN' | 'MANAGER' | 'STAFF' | 'TRAINER' | 'MEMBER'

export type UserSummary = {
  id: string
  email: string
  fullName: string
  roles: Role[]
  memberId: string | null
  trainerId: string | null
  permissions: string[]
}

export type LoginInput = { email: string; password: string }
export type RegisterInput = LoginInput & { fullName: string; phone: string }
export type PasswordChangeInput = { currentPassword: string; newPassword: string }

export type AuthSession = {
  accessToken: string
  expiresAt: string
  user: UserSummary
}

type Success<T> = { data: T }
type ErrorEnvelope = { error?: { code?: string; message?: string; fields?: Record<string, string[]> } }

export type RequestError = {
  status?: number
  code?: string
  message: string
  fields: Record<string, string[]>
}

export const api = axios.create({ baseURL: '/api/v1', timeout: 10_000 })

export function bearer(accessToken: string) {
  return { headers: { Authorization: `Bearer ${accessToken}` } }
}

export async function login(input: LoginInput) {
  const { data } = await api.post<Success<AuthSession>>('/auth/login', input)
  return data.data
}

export async function register(input: RegisterInput) {
  const { data } = await api.post<Success<UserSummary>>('/auth/register', input)
  return data.data
}

export async function loadProfile(accessToken: string, signal: AbortSignal) {
  const { data } = await api.get<Success<UserSummary>>('/auth/me', { ...bearer(accessToken), signal })
  return data.data
}

export async function logout(accessToken: string) {
  await api.post('/auth/logout', null, bearer(accessToken))
}

export async function changePassword(accessToken: string, input: PasswordChangeInput) {
  await api.post('/auth/password-changes', input, bearer(accessToken))
}

export function toRequestError(error: unknown): RequestError {
  if (!axios.isAxiosError<ErrorEnvelope>(error)) {
    return { message: 'Có lỗi xảy ra. Vui lòng thử lại.', fields: {} }
  }

  const status = error.response?.status
  const detail = error.response?.data?.error

  if (!status) {
    return { message: 'Không thể kết nối máy chủ. Vui lòng thử lại.', fields: {} }
  }

  if (status >= 500) {
    return { status, message: 'Máy chủ tạm thời không phản hồi. Vui lòng thử lại.', fields: {} }
  }

  return { status, code: detail?.code, message: detail?.message ?? 'Yêu cầu không thành công.', fields: detail?.fields ?? {} }
}

export function isSessionUnauthorized(error: RequestError) {
  return error.status === 401 && error.code === 'UNAUTHORIZED'
}

export type PasswordResetRequest = {
  id: string
  userId: string
  email: string
  fullName: string
  createdAt: string
  expiresAt: string
}

export type ResetGrant = { resetToken: string; expiresAt: string }

export async function requestPasswordReset(email: string) {
  const { data } = await api.post<Success<{ message: string }>>('/auth/password-reset-requests', { email })
  return data.data
}

export async function resetPassword(resetToken: string, newPassword: string) {
  await api.post('/auth/password-resets', { resetToken, newPassword })
}

export async function listPasswordResetRequests(accessToken: string, page: number, signal: AbortSignal) {
  type ResetPage = {
    data: PasswordResetRequest[]
    pagination: { page: number; pageSize: number; totalItems: number; totalPages: number }
  }
  const { data } = await api.get<ResetPage>('/password-reset-requests', {
    ...bearer(accessToken), params: { page }, signal,
  })
  return data
}

export async function grantPasswordReset(accessToken: string, requestId: string) {
  const { data } = await api.post<Success<ResetGrant>>(
    `/password-reset-requests/${encodeURIComponent(requestId)}/grants`, null, bearer(accessToken),
  )
  return data.data
}
