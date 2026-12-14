import { useState, type FormEvent } from 'react'
import { FormField } from '../../components/FormField'
import { Dialog, Feedback, formText, ResourceNotice, SelectField } from '../../components/Operations'
import { useSession } from '../../contexts/SessionContext'
import { displayDate, displayMoney, vietnamDate } from '../../services/clubTime'
import { mutate, queryPath, useResource, type Page } from '../../services/coreApi'
import type { Member, Membership, MembershipPlan } from '../../services/coreTypes'
import { useFormAction } from '../auth/useFormAction'

export type MembershipOperation = 'purchase' | 'renewals' | 'upgrades' | 'freezes' | 'resumptions' | 'transfers' | 'cancellations'

const actionText: Record<MembershipOperation, { title: string; success: string }> = {
  purchase: { title: 'Đăng ký gói tập', success: 'Đã tạo đăng ký. Gói có hiệu lực sau khi thanh toán đủ tại quầy.' },
  renewals: { title: 'Gia hạn gói tập', success: 'Đã tạo kỳ gia hạn chờ thanh toán.' },
  upgrades: { title: 'Nâng cấp gói tập', success: 'Đã tạo yêu cầu nâng cấp chờ thanh toán.' },
  freezes: { title: 'Bảo lưu gói tập', success: 'Đã lưu thời gian bảo lưu.' },
  resumptions: { title: 'Kết thúc bảo lưu', success: 'Đã kết thúc thời gian bảo lưu.' },
  transfers: { title: 'Chuyển nhượng gói tập', success: 'Đã chuyển nhượng phần quyền còn lại.' },
  cancellations: { title: 'Hủy đăng ký gói tập', success: 'Đã hủy đăng ký chờ.' },
}

export function MembershipAction({ memberId, operation, membership, plans, close, saved }: {
  memberId: string; operation: MembershipOperation; membership?: Membership; plans: MembershipPlan[]; close: () => void; saved: (message: string) => void
}) {
  const { session, setSession } = useSession()
  const action = useFormAction(() => setSession(null))
  const [search, setSearch] = useState('')
  const people = useResource<Page<Member>>(operation === 'transfers' ? queryPath('/members', { q: search, status: 'ACTIVE' }) : null, true)
  const freezes = useResource<Page<NonNullable<Membership['freezes']>[number]>>(operation === 'resumptions' && membership ? `/member-memberships/${membership.id}/freezes?pageSize=100` : null, true)
  const { title, success } = actionText[operation]
  const today = vietnamDate()
  const usesPlan = ['purchase', 'renewals', 'upgrades'].includes(operation)

  function save(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (!session) return
    const form = new FormData(event.currentTarget)
    const reason = formText(form, 'reason')
    const planId = formText(form, 'planId')
    let endpoint = `/member-memberships/${membership?.id}/${operation}`
    let body: Record<string, string | null>
    switch (operation) {
      case 'purchase':
        endpoint = `/members/${memberId}/memberships`
        body = { planId, requestedStartOn: formText(form, 'requestedStartOn') || null }
        break
      case 'renewals': body = { planId }; break
      case 'upgrades': body = { targetPlanId: planId }; break
      case 'freezes': body = { reason, startOn: formText(form, 'startOn'), endOnExclusive: formText(form, 'endOnExclusive') }; break
      case 'transfers': body = { reason, targetMemberId: formText(form, 'targetMemberId') }; break
      case 'resumptions':
        endpoint = `/member-memberships/${membership?.id}/freezes/${formText(form, 'freezeId')}/resumptions`
        body = { reason, resumedOn: formText(form, 'resumedOn') }
        break
      default: body = { reason }
    }
    void action.submit(async () => { await mutate(session.accessToken, endpoint, 'POST', body); saved(success) })
  }

  return (
    <Dialog title={title} close={close}>
      <form className="form-stack" onSubmit={save}>
        <Feedback error={action.error} />
        {usesPlan && <SelectField label="Chọn gói tập" name="planId" required defaultValue={operation === 'renewals' ? membership?.planId : ''}>
          <option value="">Chọn gói</option>
          {plans.filter((plan) => plan.isActive && (operation !== 'upgrades' || plan.id !== membership?.planId)).map((plan) =>
            <option key={plan.id} value={plan.id}>{plan.name} · {displayMoney(plan.priceVnd)}</option>)}
        </SelectField>}
        {operation === 'purchase' && <FormField label="Ngày bắt đầu dự kiến" name="requestedStartOn" type="date" min={today} />}
        {operation === 'freezes' && <div className="field-grid">
          <FormField label="Ngày bắt đầu bảo lưu" name="startOn" type="date" min={today} required />
          <FormField label="Ngày trở lại tập" name="endOnExclusive" type="date" min={today} required />
        </div>}
        {operation === 'resumptions' && <>
          <ResourceNotice {...freezes} empty={freezes.data?.data.every((item) => Boolean(item.resumedOn)) ? 'Chưa có kỳ bảo lưu có thể kết thúc.' : undefined} />
          <SelectField label="Kỳ bảo lưu" name="freezeId" required><option value="">Chọn kỳ</option>{freezes.data?.data.filter((item) => !item.resumedOn).map((item) =>
            <option key={item.id} value={item.id}>{displayDate(item.startOn)} – {displayDate(item.endOnExclusive)}</option>)}</SelectField>
          <FormField label="Ngày trở lại" name="resumedOn" type="date" defaultValue={today} required />
        </>}
        {operation === 'transfers' && <>
          <FormField label="Tìm hội viên nhận" name="memberSearch" value={search} onChange={(event) => setSearch(event.target.value)} />
          <ResourceNotice {...people} />
          <SelectField label="Hội viên nhận gói" name="targetMemberId" required><option value="">Chọn hội viên</option>
            {people.data?.data.filter((person) => person.id !== memberId).map((person) => <option key={person.id} value={person.id}>{person.fullName} · {person.code}</option>)}
          </SelectField>
        </>}
        {!usesPlan && <FormField label="Lý do" name="reason" maxLength={500} required />}
        <button type="submit" className="button-primary justify-self-start" disabled={action.submitting}>{action.submitting ? 'Đang lưu…' : 'Xác nhận'}</button>
      </form>
    </Dialog>
  )
}
