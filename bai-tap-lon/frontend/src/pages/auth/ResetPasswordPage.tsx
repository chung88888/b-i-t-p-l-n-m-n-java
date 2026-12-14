import type { FormEvent } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { FormField } from '../../components/FormField'
import { resetPassword } from '../../services/auth'
import { useFormAction } from './useFormAction'

export function ResetPasswordPage() {
  const navigate = useNavigate()
  const { error, submitting, submit } = useFormAction()

  function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const form = new FormData(event.currentTarget)
    void submit(async () => {
      await resetPassword(String(form.get('resetToken')).trim(), String(form.get('newPassword')))
      navigate('/dang-nhap', { replace: true, state: { passwordChanged: true } })
    })
  }

  return (
    <>
      <header className="auth-heading">
        <h1>Đặt lại mật khẩu</h1>
        <p>Nhập mã dùng một lần bạn nhận tại quầy FITZONE.</p>
      </header>
      <form className="form-stack" onSubmit={handleSubmit} aria-busy={submitting}>
        {error && <p className="notice" role="alert">{error.message}</p>}
        <FormField label="Mã đặt lại" name="resetToken" type="password" autoComplete="one-time-code" maxLength={128} required error={error?.fields.resetToken?.[0]} />
        <FormField label="Mật khẩu mới" name="newPassword" type="password" autoComplete="new-password" minLength={8} required hint="Tối thiểu 8 ký tự." error={error?.fields.newPassword?.[0]} />
        <button type="submit" className="button-primary auth-submit" disabled={submitting}>
          {submitting ? 'Đang lưu…' : 'Lưu mật khẩu mới'}
        </button>
      </form>
      <p className="auth-switch"><Link to="/quen-mat-khau">Gửi yêu cầu mới</Link> · <Link to="/dang-nhap">Đăng nhập</Link></p>
    </>
  )
}
