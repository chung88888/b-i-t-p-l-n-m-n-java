import { useState, type FormEvent } from 'react'
import { FormField } from '../../components/FormField'
import { Dialog, Feedback, formText, SelectField } from '../../components/Operations'
import { useSession } from '../../contexts/SessionContext'
import { api, bearer, toRequestError } from '../../services/auth'
import { displayMoney } from '../../services/clubTime'
import { mutate } from '../../services/coreApi'
import type { Invoice } from '../../services/coreTypes'
import type { PaymentPayload } from '../../services/paymentAttempts'
import { useFormAction } from '../auth/useFormAction'

export function PaymentDialog({ invoice, fullAmount = false, close, saved }: { invoice: Invoice; fullAmount?: boolean; close: () => void; saved: (message: string) => void }) {
  const { session, setSession, paymentAttempts } = useSession()
  const action = useFormAction(() => setSession(null))
  const attemptScope = `${session?.user.id}:${invoice.id}`
  const [pending, setPending] = useState(() => paymentAttempts.get(attemptScope))
  const [balance, setBalance] = useState(invoice.balanceVnd)
  const [amount, setAmount] = useState(pending?.payload.amountVnd ?? invoice.balanceVnd)
  const [method, setMethod] = useState<PaymentPayload['method']>(pending?.payload.method ?? 'CASH')
  const [reference, setReference] = useState(pending?.payload.reference ?? '')
  const [fullPayment, setFullPayment] = useState(fullAmount)
  const [keyConflict, setKeyConflict] = useState(false)

  function pay(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (!session || action.submitting || keyConflict) return
    const form = new FormData(event.currentTarget)
    const attempt = paymentAttempts.begin(attemptScope, {
      amountVnd: amount, method,
      reference: method === 'BANK_TRANSFER' ? formText(form, 'reference') : null,
    })
    setPending(attempt)

    void action.submit(async () => {
      try {
        const response = await mutate<{ balanceVnd: string }>(
          session.accessToken, `/invoices/${invoice.id}/payments`, 'POST', attempt.payload, attempt.key,
        )
        paymentAttempts.clear(attemptScope, attempt.key)
        saved(response.balanceVnd === '0' ? 'Đã tất toán hóa đơn.' : `Đã xác nhận thu tiền. Còn ${displayMoney(response.balanceVnd)}.`)
      } catch (reason) {
        const error = toRequestError(reason)
        paymentAttempts.fail(attemptScope, attempt.key, error.status)
        if (error.status === 409) {
          const { data } = await api.get<{ data: Invoice }>(`/invoices/${invoice.id}`, bearer(session.accessToken))
          const fresh = data.data
          setBalance(fresh.balanceVnd)
          if (!['OPEN', 'PARTIALLY_PAID'].includes(fresh.status)) {
            paymentAttempts.clear(attemptScope, attempt.key)
            saved(fresh.status === 'PAID' ? 'Hóa đơn đã được tất toán. Đã cập nhật số dư.' : 'Hóa đơn không còn chờ thanh toán.')
            return
          }
          if (error.code === 'IDEMPOTENCY_CONFLICT') {
            setKeyConflict(true)
          } else {
            paymentAttempts.clear(attemptScope, attempt.key)
            setAmount(fresh.balanceVnd)
            setFullPayment(fullAmount || error.code === 'PAYMENT_FULL_AMOUNT_REQUIRED')
          }
        }
        setPending(paymentAttempts.get(attemptScope))
        throw reason
      }
    })
  }

  return (
    <Dialog title={`Thu tiền · ${invoice.code}`} close={close} locked={action.submitting}>
      <form className="form-stack" onSubmit={pay}>
        <p>Còn phải thu <strong>{displayMoney(balance)}</strong></p>
        <Feedback error={action.error} />
        {pending && !action.submitting && <p className="notice">{keyConflict
          ? 'Cần đối chiếu giao dịch của hóa đơn tại quầy trước khi thu thêm.'
          : 'Chưa xác định kết quả lần thu trước. Gửi lại đúng giao dịch đã nhập để lấy kết quả.'}</p>}
        <FormField label="Số tiền nhận (₫)" name="amountVnd" inputMode="numeric" pattern="[1-9][0-9]{0,18}" value={amount} onChange={(event) => setAmount(event.target.value)} readOnly={Boolean(pending || fullPayment)} required />
        <SelectField label="Phương thức" value={method} onChange={(event) => setMethod(event.target.value as PaymentPayload['method'])} disabled={Boolean(pending)}>
          <option value="CASH">Tiền mặt</option><option value="BANK_TRANSFER">Chuyển khoản</option>
        </SelectField>
        {method === 'BANK_TRANSFER' && <FormField label="Mã giao dịch ngân hàng" name="reference" required maxLength={120} value={reference} onChange={(event) => setReference(event.target.value)} readOnly={Boolean(pending)} />}
        <button className="button-primary justify-self-start" type="submit" disabled={action.submitting || keyConflict}>
          {action.submitting ? 'Đang xác nhận…' : pending ? 'Kiểm tra lại giao dịch' : 'Xác nhận đã nhận tiền'}
        </button>
      </form>
    </Dialog>
  )
}
