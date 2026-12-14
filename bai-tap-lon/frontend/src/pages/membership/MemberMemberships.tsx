import { useState } from 'react'
import { Plus } from 'lucide-react'
import { Dialog, Feedback, Pager, ResourceNotice, Status } from '../../components/Operations'
import { displayDate, displayMoney } from '../../services/clubTime'
import { queryPath, useResource, type Page } from '../../services/coreApi'
import type { Invoice, Membership, MembershipEvent, MembershipPlan } from '../../services/coreTypes'
import { MembershipAction, type MembershipOperation } from './MembershipAction'
import { PaymentDialog } from './PaymentDialog'

type Selection = { operation: MembershipOperation; membership?: Membership }

export function MemberMemberships({ memberId, staff, canPay }: { memberId: string; staff: boolean; canPay: boolean }) {
  const [page, setPage] = useState(1)
  const [selected, setSelected] = useState<Selection>()
  const [invoice, setInvoice] = useState<Invoice>()
  const [history, setHistory] = useState<Membership>()
  const [success, setSuccess] = useState('')
  const result = useResource<Page<Membership>>(queryPath(`/members/${memberId}/memberships`, { page }), true)
  const plans = useResource<Page<MembershipPlan>>(queryPath('/membership-plans', { pageSize: 100 }), true)

  function saved(message: string) {
    setSuccess(message)
    setSelected(undefined)
    setInvoice(undefined)
    result.reload()
  }

  return (
    <section className="panel operation-panel" aria-label="Gói tập của hội viên">
      <div className="section-heading">
        <h2>Gói đã đăng ký</h2>
        <button className="button-primary" type="button" onClick={() => setSelected({ operation: 'purchase' })}><Plus size={17} /> Đăng ký gói</button>
      </div>
      <Feedback success={success} />
      <ResourceNotice {...result} empty={result.data?.data.length === 0 ? 'Chưa có gói tập đã đăng ký.' : undefined} />
      {result.data?.data.map((membership) => (
        <article className="membership-row" key={membership.id}>
          <div>
            <h3>{membership.planName ?? plans.data?.data.find((plan) => plan.id === membership.planId)?.name ?? `Gói ${membership.planId}`}</h3>
            <p>{displayDate(membership.startsOn)} đến trước {displayDate(membership.endsOnExclusive)}</p>
            {membership.remainingPtSessions !== null && <p>{membership.remainingPtSessions} buổi PT còn lại · {membership.reservedPtSessions ?? 0} đã giữ</p>}
            {membership.invoice && <p>{membership.invoice.code} · Còn phải thu {displayMoney(membership.invoice.balanceVnd)}</p>}
          </div>
          <div className="line-actions">
            <Status value={membership.status} />
            <button type="button" className="button-secondary" onClick={() => setHistory(membership)}>Lịch sử</button>
            {['ACTIVE', 'EXPIRED'].includes(membership.status) && <button type="button" className="button-secondary" onClick={() => setSelected({ operation: 'renewals', membership })}>Gia hạn</button>}
            {staff && membership.status === 'ACTIVE' && <>
              <button type="button" className="button-secondary" onClick={() => setSelected({ operation: 'upgrades', membership })}>Nâng cấp</button>
              <button type="button" className="button-secondary" onClick={() => setSelected({ operation: 'freezes', membership })}>Bảo lưu</button>
              <button type="button" className="button-secondary" onClick={() => setSelected({ operation: 'transfers', membership })}>Chuyển nhượng</button>
            </>}
            {staff && membership.status === 'FROZEN' && <button type="button" className="button-secondary" onClick={() => setSelected({ operation: 'resumptions', membership })}>Kết thúc bảo lưu</button>}
            {staff && (membership.canCancelUnpaid ?? (membership.status === 'PENDING_PAYMENT' && membership.invoice?.status === 'OPEN')) &&
              <button className="button-secondary danger-text" type="button" onClick={() => setSelected({ operation: 'cancellations', membership })}>Hủy đăng ký</button>}
            {membership.invoice && canPay && ['OPEN', 'PARTIALLY_PAID'].includes(membership.invoice.status) &&
              <button className="button-primary" type="button" onClick={() => setInvoice(membership.invoice ?? undefined)}>Thu tiền</button>}
          </div>
        </article>
      ))}
      {result.data && <Pager data={result.data} onPage={setPage} />}
      {selected && <MembershipAction memberId={memberId} {...selected} plans={plans.data?.data ?? []} close={() => setSelected(undefined)} saved={saved} />}
      {invoice && <PaymentDialog invoice={invoice} close={() => setInvoice(undefined)} saved={saved} />}
      {history && <MembershipHistory membership={history} close={() => setHistory(undefined)} />}
    </section>
  )
}

const eventNames: Record<string, string> = { PURCHASE: 'Đăng ký', RENEWAL: 'Gia hạn', UPGRADE: 'Nâng cấp', FREEZE: 'Bảo lưu', UNFREEZE: 'Kết thúc bảo lưu', TRANSFER: 'Chuyển nhượng', CANCEL: 'Hủy' }

function MembershipHistory({ membership, close }: { membership: Membership; close: () => void }) {
  const [page, setPage] = useState(1)
  const result = useResource<Page<MembershipEvent>>(queryPath(`/member-memberships/${membership.id}/transactions`, { page }), true)
  return (
    <Dialog title="Lịch sử gói tập" close={close}>
      <ResourceNotice {...result} empty={result.data?.data.length === 0 ? 'Chưa có thay đổi.' : undefined} />
      {result.data?.data.map((event) => <p className="history-row" key={event.id}>{displayDate(event.effectiveOn)} · <strong>{eventNames[event.type] ?? event.type}</strong>{event.reason ? ` · ${event.reason}` : ''}</p>)}
      {result.data && <Pager data={result.data} onPage={setPage} />}
    </Dialog>
  )
}
