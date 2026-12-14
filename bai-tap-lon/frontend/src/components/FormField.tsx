import { Eye, EyeOff } from 'lucide-react'
import { useId, useState, type ComponentPropsWithoutRef } from 'react'

type FormFieldProps = ComponentPropsWithoutRef<'input'> & {
  label: string
  hint?: string
  error?: string
}

export function FormField({ label, hint, error, type = 'text', ...input }: FormFieldProps) {
  const id = useId()
  const [revealed, setRevealed] = useState(false)
  const isPassword = type === 'password'
  const description = error ? `${id}-error` : hint ? `${id}-hint` : undefined

  return (
    <div className="form-field">
      <label htmlFor={id}>{label}</label>
      <div className="input-wrap">
        <input
          {...input}
          id={id}
          type={isPassword && revealed ? 'text' : type}
          className={isPassword ? 'password-input' : undefined}
          aria-invalid={error ? true : undefined}
          aria-describedby={description}
        />
        {isPassword && (
          <button
            type="button"
            className="password-toggle"
            onClick={() => setRevealed((value) => !value)}
            aria-label={revealed ? 'Ẩn mật khẩu' : 'Hiện mật khẩu'}
            aria-controls={id}
          >
            {revealed ? <EyeOff size={18} aria-hidden="true" /> : <Eye size={18} aria-hidden="true" />}
          </button>
        )}
      </div>
      {error ? <small className="form-error" id={description}>{error}</small>
        : hint && <small className="form-hint" id={description}>{hint}</small>}
    </div>
  )
}
