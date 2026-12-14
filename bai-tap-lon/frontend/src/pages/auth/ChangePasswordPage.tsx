import type { FormEvent } from 'react'
import { useNavigate } from 'react-router-dom'
import { FormField } from '../../components/FormField'
import { useSession } from '../../contexts/SessionContext'
import { changePassword } from '../../services/auth'
import { useFormAction } from './useFormAction'

export function ChangePasswordPage() {
  const { session, setSession } = useSession()
  const { error, submitting, submit } = useFormAction(() => setSession(null))
  const navigate = useNavigate()

  function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (!session) return

    const form = new FormData(event.currentTarget)
    void submit(async () => {
      await changePassword(session.accessToken, {
        currentPassword: String(form.get('currentPassword')),
        newPassword: String(form.get('newPassword')),
      })
      setSession(null)
      navigate('/dang-nhap', { replace: true, state: { passwordChanged: true } })
    })
  }

  return (
    <>
      <header className="workspace-header">
        <h1>Đổi mật khẩu</h1>
        <p>Sau khi đổi mật khẩu, hãy đăng nhập lại trên các thiết bị của bạn.</p>
      </header>
      <form className="panel account-panel form-stack" onSubmit={handleSubmit} aria-busy={submitting}>
        {error && <p className="notice" role="alert">{error.message}</p>}
        <FormField label="Mật khẩu hiện tại" name="currentPassword" type="password" autoComplete="current-password" required error={error?.fields.currentPassword?.[0]} />
        <FormField label="Mật khẩu mới" name="newPassword" type="password" autoComplete="new-password" required minLength={8} hint="Tối thiểu 8 ký tự." error={error?.fields.newPassword?.[0]} />
        <button type="submit" className="button-primary justify-self-start" disabled={submitting}>
          {submitting ? 'Đang lưu…' : 'Lưu mật khẩu'}
        </button>
      </form>
    </>
  )
}
