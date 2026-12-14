import type { FormEvent } from 'react'
import { FormField } from '../../components/FormField'
import { Dialog, Feedback, formText } from '../../components/Operations'
import { useSession } from '../../contexts/SessionContext'
import type { Booking } from '../../services/bookingTypes'
import { mutate } from '../../services/coreApi'
import { useFormAction } from '../auth/useFormAction'

export function BookingAction({ item, kind, operation, close, saved }: {
  item: Booking; kind: 'class' | 'pt'; operation: 'cancel' | 'attend' | 'noShow'; close: () => void; saved: () => void
}) {
  const { session, setSession } = useSession()
  const action = useFormAction(() => setSession(null))
  const title = operation === 'cancel' ? 'Hủy lịch' : operation === 'noShow' ? 'Xác nhận vắng mặt' : kind === 'pt' ? 'Hoàn thành buổi PT' : 'Điểm danh tham dự'

  function confirm(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (!session) return
    const resource = kind === 'class' ? '/class-bookings' : '/pt-sessions'
    const body = operation === 'cancel'
      ? { reason: formText(new FormData(event.currentTarget), 'reason') || null }
      : { status: operation === 'noShow' ? 'NO_SHOW' : kind === 'class' ? 'ATTENDED' : 'COMPLETED' }
    void action.submit(async () => {
      await mutate(session.accessToken, `${resource}/${item.id}/${operation === 'cancel' ? 'cancellations' : 'attendance'}`, 'POST', body)
      saved()
    })
  }

  return (
    <Dialog title={title} close={close}>
      <form className="form-stack" onSubmit={confirm}>
        <p>{item.memberName} · {item.title ?? 'PT cá nhân'}</p>
        <Feedback error={action.error} />
        {operation === 'cancel' && <FormField name="reason" label="Lý do hủy" maxLength={500} />}
        <button type="submit" className="button-primary justify-self-start" disabled={action.submitting}>Xác nhận</button>
      </form>
    </Dialog>
  )
}
