import { useState, type FormEvent } from 'react'
import { Link } from 'react-router-dom'
import { FormField } from '../../components/FormField'
import { requestPasswordReset } from '../../services/auth'
import { useFormAction } from './useFormAction'

export function RequestResetPage() {
  const [confirmation, setConfirmation] = useState('')
  const { error, submitting, submit } = useFormAction()

  function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const form = new FormData(event.currentTarget)
    setConfirmation('')
    void submit(async () => {
      const response = await requestPasswordReset(String(form.get('email')).trim())
      setConfirmation(response.message)
    })
  }

  return (
    <>
      <header className="auth-heading">
        <h1>Quên mật khẩu</h1>
        <p>Gửi yêu cầu rồi đến quầy FITZONE để xác minh danh tính và nhận mã đặt lại.</p>
      </header>
      <form className="form-stack" onSubmit={handleSubmit} aria-busy={submitting}>
        {error && <p className="notice" role="alert">{error.message}</p>}
        {confirmation && <p className="notice notice-success" role="status">{confirmation}</p>}
        <FormField label="Email tài khoản" name="email" type="email" autoComplete="email" maxLength={254} required error={error?.fields.email?.[0]} />
        <button type="submit" className="button-primary auth-submit" disabled={submitting}>
          {submitting ? 'Đang gửi…' : 'Gửi yêu cầu'}
        </button>
      </form>
      <p className="auth-switch">Đã có mã? <Link to="/dat-lai-mat-khau">Đặt lại mật khẩu</Link> · <Link to="/dang-nhap">Đăng nhập</Link></p>
    </>
  )
}
