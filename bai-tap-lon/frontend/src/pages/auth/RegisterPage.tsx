import { ArrowRight } from 'lucide-react'
import type { FormEvent } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { FormField } from '../../components/FormField'
import { register } from '../../services/auth'
import { useFormAction } from './useFormAction'

export function RegisterPage() {
  const navigate = useNavigate()
  const { error, submitting, submit } = useFormAction()

  function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const form = new FormData(event.currentTarget)
    void submit(async () => {
      await register({
        fullName: String(form.get('fullName')).trim(),
        email: String(form.get('email')).trim(),
        phone: String(form.get('phone')).trim(),
        password: String(form.get('password')),
      })
      navigate('/dang-nhap', { replace: true, state: { registered: true } })
    })
  }

  return (
    <>
      <header className="auth-heading">
        <h1>Đăng ký hội viên</h1>
        <p>Tạo tài khoản để sử dụng cổng hội viên FITZONE.</p>
      </header>
      <form className="form-stack" onSubmit={handleSubmit} aria-busy={submitting}>
        {error && <p className="notice" role="alert">{error.message}</p>}
        <FormField label="Họ và tên" name="fullName" autoComplete="name" required maxLength={180} error={error?.fields.fullName?.[0]} />
        <FormField label="Email" name="email" type="email" autoComplete="email" required maxLength={254} placeholder="email@vidu.vn" error={error?.fields.email?.[0]} />
        <FormField label="Số điện thoại" name="phone" type="tel" autoComplete="tel" required pattern={'\\+?[0-9]{8,15}'} maxLength={16} hint="Nhập 8–15 chữ số, có thể bắt đầu bằng dấu +." error={error?.fields.phone?.[0]} />
        <FormField label="Mật khẩu" name="password" type="password" autoComplete="new-password" required minLength={8} hint="Tối thiểu 8 ký tự." error={error?.fields.password?.[0]} />
        <button className="button-primary auth-submit" type="submit" disabled={submitting}>
          {submitting ? 'Đang đăng ký…' : 'Tạo tài khoản'} {!submitting && <ArrowRight size={17} aria-hidden="true" />}
        </button>
      </form>
      <p className="auth-switch">Đã có tài khoản? <Link to="/dang-nhap">Đăng nhập</Link></p>
    </>
  )
}
