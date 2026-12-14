import { useEffect, useState } from 'react'
import { Navigate, useOutletContext } from 'react-router-dom'
import { useSession } from '../../contexts/SessionContext'
import { canManagePasswordResets } from '../../routes/access'
import {
  grantPasswordReset,
  listPasswordResetRequests,
  toRequestError,
  type PasswordResetRequest,
  type ResetGrant,
  type UserSummary,
} from '../../services/auth'
import { useFormAction } from './useFormAction'

const vietnamDateTime = new Intl.DateTimeFormat('vi-VN', {
  dateStyle: 'short', timeStyle: 'short', timeZone: 'Asia/Ho_Chi_Minh',
})

function formatDate(iso: string) {
  return vietnamDateTime.format(new Date(iso))
}

export function ResetQueuePage() {
  const profile = useOutletContext<UserSummary>()
  const { session } = useSession()
  if (!session) return <Navigate to="/dang-nhap" replace />
  if (!canManagePasswordResets(profile.roles)) return <Navigate to="/403" replace />
  return <ResetQueue accessToken={session.accessToken} />
}

type QueueState =
  | { type: 'loading' }
  | { type: 'error'; message: string }
  | { type: 'loaded'; requests: PasswordResetRequest[]; totalPages: number }

function ResetQueue({ accessToken }: { accessToken: string }) {
  const [queue, setQueue] = useState<QueueState>({ type: 'loading' })
  const [page, setPage] = useState(1)
  const [refreshKey, setRefreshKey] = useState(0)
  const [grant, setGrant] = useState<(ResetGrant & { name: string }) | null>(null)
  const { setSession } = useSession()
  const { error, submit, submitting } = useFormAction(() => setSession(null))

  useEffect(() => {
    const request = new AbortController()

    listPasswordResetRequests(accessToken, page, request.signal)
      .then(({ data, pagination }) => {
        setQueue({ type: 'loaded', requests: data, totalPages: pagination.totalPages })
      })
      .catch((reason: unknown) => {
        if (request.signal.aborted) return

        const error = toRequestError(reason)
        if (error.status === 401) setSession(null)
        else setQueue({ type: 'error', message: error.message })
      })

    return () => request.abort()
  }, [accessToken, page, refreshKey, setSession])

  function reload(nextPage: number) {
    setQueue({ type: 'loading' })
    setPage(nextPage)
    setRefreshKey((value) => value + 1)
  }

  function handleGrant(request: PasswordResetRequest) {
    setGrant(null)
    void submit(async () => {
      const result = await grantPasswordReset(accessToken, request.id)
      setGrant({ ...result, name: request.fullName })
      reload(1)
    })
  }

  return (
    <>
      <header className="workspace-header">
        <h1>Yêu cầu đặt lại mật khẩu</h1>
        <p>Chỉ cấp mã khi đã xác minh danh tính của người dùng tại quầy.</p>
      </header>

      {grant && (
        <section className="notice notice-success reset-grant" aria-label="Mã đặt lại vừa cấp">
          <p>Mã dùng một lần cho <strong>{grant.name}</strong>. Hết hạn lúc {formatDate(grant.expiresAt)}.</p>
          <code>{grant.resetToken}</code>
          <button className="button-secondary" type="button" onClick={() => setGrant(null)}>Ẩn mã</button>
        </section>
      )}

      {error && <p className="notice mb-4" role="alert">{error.message}</p>}
      <section className="panel reset-queue" aria-label="Yêu cầu đang chờ">
        {queue.type === 'loading' && <p role="status">Đang tải yêu cầu…</p>}
        {queue.type === 'error' && (
          <div role="alert">
            <p>{queue.message}</p>
            <button className="button-secondary mt-4" type="button" onClick={() => reload(page)}>Thử lại</button>
          </div>
        )}
        {queue.type === 'loaded' && (
          <>
            {queue.requests.length === 0 ? <p>Chưa có yêu cầu đang chờ.</p> : (
              <ul className="reset-list">
                {queue.requests.map((request) => (
                  <li key={request.id}>
                    <div>
                      <strong>{request.fullName}</strong>
                      <p>{request.email}</p>
                      <p>Gửi lúc {formatDate(request.createdAt)}</p>
                    </div>
                    <button
                      className="button-secondary"
                      type="button"
                      disabled={submitting}
                      onClick={() => handleGrant(request)}
                    >
                      {submitting ? 'Đang xử lý…' : 'Đã xác minh, cấp mã'}
                    </button>
                  </li>
                ))}
              </ul>
            )}
            {(page > 1 || queue.totalPages > 1) && (
              <div className="reset-paging" aria-label="Phân trang yêu cầu">
                <button className="button-secondary" type="button" disabled={submitting || page <= 1} onClick={() => reload(page - 1)}>Trang trước</button>
                <span>Trang {page}</span>
                <button className="button-secondary" type="button" disabled={submitting || page >= queue.totalPages} onClick={() => reload(page + 1)}>Trang sau</button>
              </div>
            )}
          </>
        )}
      </section>
    </>
  )
}
