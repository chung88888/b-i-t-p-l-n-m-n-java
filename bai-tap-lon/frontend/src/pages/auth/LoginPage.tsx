import { ArrowRight } from 'lucide-react'
import type { FormEvent } from 'react'
import { Link, useLocation } from 'react-router-dom'
import { FormField } from '../../components/FormField'
import { useSession } from '../../contexts/SessionContext'
import { login } from '../../services/auth'
import { useFormAction } from './useFormAction'

export function LoginPage() {
  const { setSession, memberRelogin } = useSession()
  const { state } = useLocation()
  const { error, submitting, submit } = useFormAction()

  function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const form = new FormData(event.currentTarget)
    void submit(async () => {
      const session = await login({
        email: String(form.get('email')).trim(),
        password: String(form.get('password')),
      })
      setSession(session)
    })
  }

  return (
    <>
      <header className="auth-heading">
        <h1>Đăng nhập</h1>
        <p>Truy cập tài khoản FITZONE của bạn.</p>
      </header>
      <form className="form-stack" onSubmit={handleSubmit} aria-busy={submitting}>
        {state?.registered && !error && <p className="notice notice-success" role="status">Đã tạo tài khoản. Hãy đăng nhập để tiếp tục.</p>}
        {state?.passwordChanged && !error && <p className="notice notice-success" role="status">Đã đổi mật khẩu. Hãy đăng nhập lại.</p>}
        {memberRelogin && !error && <p className="notice notice-success" role="status">Đã liên kết hồ sơ. Hãy đăng nhập lại.</p>}
        {error && <p className="notice" role="alert">{error.message}</p>}
        <FormField label="Email" name="email" type="email" autoComplete="username" required maxLength={254} placeholder="email@vidu.vn" error={error?.fields.email?.[0]} />
        <FormField label="Mật khẩu" name="password" type="password" autoComplete="current-password" required error={error?.fields.password?.[0]} />
        <Link className="auth-help" to="/quen-mat-khau">Quên mật khẩu?</Link>
        <button className="button-primary auth-submit" type="submit" disabled={submitting}>
          {submitting ? 'Đang đăng nhập…' : 'Đăng nhập'} {!submitting && <ArrowRight size={17} aria-hidden="true" />}
        </button>
      </form>
      <p className="auth-switch">Chưa có tài khoản? <Link to="/dang-ky">Đăng ký hội viên</Link></p>
    </>
  )
}
