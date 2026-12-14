import { useState, type FormEvent } from 'react'
import { FormField } from '../../components/FormField'
import { Feedback, formText, PageHeader, Pager, ResourceNotice, SelectField, Status } from '../../components/Operations'
import { displayDate, displayMoney, formatClubTime } from '../../services/clubTime'
import { queryPath, useResource, type Page } from '../../services/coreApi'
import type { Invoice } from '../../services/coreTypes'
import { PaymentDialog } from '../membership/PaymentDialog'
import { sourceNames } from './revenueSources'
import './reports.css'

type InvoiceRow = Invoice & { type: string; issuedAt: string; memberId: string | null }
type Payment = { id: string; invoiceId: string; type: string; amountVnd: string; method: string; confirmedAt: string; reference: string | null }
type Debt = { id: string; invoiceId: string; memberId: string; balanceVnd: string; status: string; dueOn: string | null }
const tabs = [{ id: 'invoices', label: 'Hóa đơn' }, { id: 'payments', label: 'Khoản đã thu' }, { id: 'debts', label: 'Công nợ' }] as const
type Tab = typeof tabs[number]['id']

export function FinancePage() {
  const [tab, setTab] = useState<Tab>('invoices')
  const [page, setPage] = useState(1)
  const [filter, setFilter] = useState({ from: '', to: '', type: '', status: '' })
  const [invoice, setInvoice] = useState<Invoice>()
  const [feedback, setFeedback] = useState('')
  const invoices = useResource<Page<InvoiceRow>>(tab === 'invoices' ? queryPath('/invoices', { page, ...filter }) : null, true)
  const payments = useResource<Page<Payment>>(tab === 'payments' ? queryPath('/payments', { page, from: filter.from, to: filter.to, type: filter.type }) : null, true)
  const debts = useResource<Page<Debt>>(tab === 'debts' ? queryPath('/debts', { page, status: filter.status }) : null, true)
  const current = tab === 'invoices' ? invoices : tab === 'payments' ? payments : debts

  function apply(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const form = new FormData(event.currentTarget)
    setFilter({ from: formText(form, 'from'), to: formText(form, 'to'), type: formText(form, 'type'), status: formText(form, 'status') })
    setPage(1)
  }

  return <>
    <PageHeader title="Tài chính" description="Tra cứu hóa đơn, đối chiếu khoản thu và theo dõi công nợ." />
    <section className="panel operation-panel">
      <nav className="record-tabs" aria-label="Phân hệ tài chính">
        {tabs.map((option) => <button key={option.id} type="button" aria-current={tab === option.id ? 'page' : undefined} onClick={() => {
          setTab(option.id); setPage(1); setFilter({ from: '', to: '', type: '', status: '' })
        }}>{option.label}</button>)}
      </nav>
      <form className="filter-bar" key={tab} onSubmit={apply}>
        {tab !== 'debts' && <>
          <FormField type="date" name="from" label="Từ ngày" />
          <FormField type="date" name="to" label="Đến ngày" />
          <SelectField label="Nguồn" name="type"><option value="">Tất cả nguồn</option>
            {Object.entries(sourceNames).map(([key, label]) => <option key={key} value={key}>{label}</option>)}
          </SelectField>
        </>}
        {tab === 'invoices' && <SelectField label="Trạng thái" name="status">
          <option value="">Tất cả</option><option value="OPEN">Chờ thu</option><option value="PARTIALLY_PAID">Đã thu một phần</option>
          <option value="PAID">Đã thanh toán</option><option value="VOID">Đã hủy</option>
        </SelectField>}
        {tab === 'debts' && <SelectField label="Trạng thái" name="status">
          <option value="">Tất cả</option><option value="OPEN">Chưa tất toán</option><option value="SETTLED">Đã tất toán</option><option value="VOID">Đã hủy</option>
        </SelectField>}
        <button className="button-secondary" type="submit">Lọc chứng từ</button>
      </form>
      <Feedback success={feedback} />
      <ResourceNotice {...current} empty={current.data?.data.length === 0 ? 'Không có chứng từ phù hợp.' : undefined} />
      {tab === 'invoices' && Boolean(invoices.data?.data.length) && <div className="table-wrap"><table className="data-table">
        <thead><tr><th>Hóa đơn</th><th>Nguồn</th><th>Ngày lập</th><th>Tổng</th><th>Còn phải thu</th><th>Trạng thái</th><th>Thao tác</th></tr></thead>
        <tbody>{invoices.data?.data.map((item) => <tr key={item.id}><td className="mono">{item.code}</td>
          <td>{sourceNames[item.type]}</td><td>{formatClubTime(item.issuedAt)}</td><td className="report-money">{displayMoney(item.totalVnd)}</td>
          <td className="report-money">{displayMoney(item.balanceVnd)}</td><td><Status value={item.status} /></td>
          <td>{['OPEN', 'PARTIALLY_PAID'].includes(item.status) && <button className="text-link" type="button" onClick={() => setInvoice(item)}>Thu tiền</button>}</td>
        </tr>)}</tbody>
      </table></div>}
      {tab === 'payments' && Boolean(payments.data?.data.length) && <div className="table-wrap"><table className="data-table">
        <thead><tr><th>Giao dịch</th><th>Nguồn</th><th>Thời gian</th><th>Phương thức</th><th>Số tiền</th><th>Tham chiếu</th></tr></thead>
        <tbody>{payments.data?.data.map((item) => <tr key={item.id}><td>#{item.id}</td><td>{sourceNames[item.type]}</td>
          <td>{formatClubTime(item.confirmedAt)}</td><td>{item.method === 'CASH' ? 'Tiền mặt' : 'Chuyển khoản'}</td>
          <td className="report-money">{displayMoney(item.amountVnd)}</td><td>{item.reference ?? '—'}</td></tr>)}</tbody>
      </table></div>}
      {tab === 'debts' && Boolean(debts.data?.data.length) && <div className="table-wrap"><table className="data-table">
        <thead><tr><th>Hóa đơn</th><th>Hội viên</th><th>Đến hạn</th><th>Còn phải thu</th><th>Trạng thái</th></tr></thead>
        <tbody>{debts.data?.data.map((item) => <tr key={item.id}><td>#{item.invoiceId}</td><td>#{item.memberId}</td><td>{displayDate(item.dueOn)}</td>
          <td className="report-money">{displayMoney(item.balanceVnd)}</td><td>{item.status === 'SETTLED' ? 'Đã tất toán' : <Status value={item.status} />}</td></tr>)}</tbody>
      </table></div>}
      {current.data && <Pager data={current.data as Page<InvoiceRow | Payment | Debt>} onPage={setPage} />}
    </section>
    {invoice && <PaymentDialog invoice={invoice} close={() => setInvoice(undefined)} saved={(message) => {
      setFeedback(message)
      setInvoice(undefined)
      invoices.reload()
    }} />}
  </>
}
