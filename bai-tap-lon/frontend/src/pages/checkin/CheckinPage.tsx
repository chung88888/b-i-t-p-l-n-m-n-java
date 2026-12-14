import { ClipboardCheck, ScanLine } from 'lucide-react'
import { useState, type FormEvent } from 'react'
import { useOutletContext } from 'react-router-dom'
import { FormField } from '../../components/FormField'
import { Feedback, formText, PageHeader, Pager, ResourceNotice, SelectField } from '../../components/Operations'
import { useSession } from '../../contexts/SessionContext'
import type { UserSummary } from '../../services/auth'
import { formatClubTime } from '../../services/clubTime'
import { mutate, queryPath, useRequestKey, useResource, type Page } from '../../services/coreApi'
import type { Checkin } from '../../services/coreTypes'
import { useFormAction } from '../auth/useFormAction'

type Credential = { qrPayload: string; expiresAt: string }
type CheckinFilters = { from: string; to: string }

export function CheckinPage() {
  const { session, setSession } = useSession()
  const action = useFormAction(() => setSession(null))
  const key = useRequestKey()
  const [revision, setRevision] = useState(0)
  const [receipt, setReceipt] = useState<Checkin>()
  const [method, setMethod] = useState<Checkin['method']>('MEMBER_CODE')

  function checkIn(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (!session) return
    const element = event.currentTarget
    const values = new FormData(element)
    const body = { method, credential: formText(values, 'credential') }
    setReceipt(undefined)
    void action.submit(async () => {
      const result = await mutate<Checkin>(session.accessToken, '/checkins', 'POST', body, key.forPayload(body))
      key.clear()
      setReceipt(result)
      setRevision((current) => current + 1)
      element.reset()
    })
  }

  return (
    <>
      <PageHeader title="Check-in" description="Kiểm tra quyền vào cửa bằng mã hội viên hoặc mã QR mô phỏng." />
      <div className="checkin-grid">
        <section className="panel operation-panel">
          <div className="section-heading"><h2><ScanLine size={22} /> Ghi nhận lượt vào</h2></div>
          <form className="form-stack" onSubmit={checkIn}>
            <Feedback error={action.error} success={receipt && `Đã check-in ${receipt.memberName} · ${receipt.memberCode} lúc ${formatClubTime(receipt.checkedInAt)}.`} />
            <SelectField label="Cách check-in" value={method} onChange={(event) => setMethod(event.target.value as Checkin['method'])}>
              <option value="MEMBER_CODE">Mã hội viên</option><option value="DEMO_QR">Mã QR mô phỏng</option>
            </SelectField>
            <FormField key={method} name="credential" label={method === 'MEMBER_CODE' ? 'Mã hội viên' : 'Nội dung mã QR'} autoComplete="off" required maxLength={256} />
            <button type="submit" className="button-primary justify-self-start" disabled={action.submitting}><ClipboardCheck size={17} /> Ghi nhận check-in</button>
          </form>
        </section>
        <CheckinHistory key={revision} />
      </div>
    </>
  )
}

export function MemberCheckinPage() {
  const profile = useOutletContext<UserSummary>()
  const { session, setSession } = useSession()
  const action = useFormAction(() => setSession(null))
  const [credential, setCredential] = useState<Credential>()
  const [copied, setCopied] = useState(false)

  function issue() {
    if (!session || !profile.memberId) return
    setCopied(false)
    setCredential(undefined)
    void action.submit(async () => setCredential(await mutate<Credential>(session.accessToken, `/members/${profile.memberId}/checkin-credentials`, 'POST')))
  }

  return (
    <>
      <PageHeader title="Check-in của tôi" description="Tạo mã dùng một lần và xuất trình tại quầy FITZONE." />
      <div className="checkin-grid">
        <section className="panel operation-panel">
          <div className="section-heading"><h2>Mã QR mô phỏng</h2></div>
          <Feedback error={action.error} />
          {credential && <div className="credential-block">
            <p>Mã hết hạn lúc {formatClubTime(credential.expiresAt)}.</p>
            <code>{credential.qrPayload}</code>
            {typeof navigator.clipboard?.writeText === 'function' &&
              <button className="button-secondary" type="button" onClick={() => void navigator.clipboard.writeText(credential.qrPayload).then(() => setCopied(true), () => setCopied(false))}>
                {copied ? 'Đã sao chép' : 'Sao chép mã'}
              </button>}
          </div>}
          <button className="button-primary" type="button" disabled={action.submitting || !profile.memberId} onClick={issue}>Tạo mã check-in</button>
        </section>
        {profile.memberId && <CheckinHistory memberId={profile.memberId} />}
      </div>
    </>
  )
}

export function CheckinHistory({ memberId }: { memberId?: string }) {
  const [page, setPage] = useState(1)
  const [filters, setFilters] = useState<CheckinFilters>({ from: '', to: '' })
  const result = useResource<Page<Checkin>>(queryPath(memberId ? `/members/${memberId}/checkins` : '/checkins', { page, ...filters }), true)

  function apply(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const form = new FormData(event.currentTarget)
    setFilters({ from: formText(form, 'from'), to: formText(form, 'to') })
    setPage(1)
  }

  return (
    <section className="panel operation-panel">
      <div className="section-heading"><h2>Lịch sử lượt vào</h2></div>
      <form className="filter-bar" onSubmit={apply}>
        <FormField name="from" label="Từ ngày" type="date" />
        <FormField name="to" label="Đến ngày" type="date" />
        <button type="submit" className="button-secondary">Lọc</button>
      </form>
      <ResourceNotice {...result} empty={result.data?.data.length === 0 ? 'Chưa có lượt vào trong khoảng đã chọn.' : undefined} />
      {result.data && result.data.data.length > 0 && <div className="table-wrap">
        <table className="data-table"><thead><tr><th>Hội viên</th><th>Thời gian</th><th>Hình thức</th></tr></thead>
          <tbody>{result.data.data.map((item) => <tr key={item.id}>
            <td><strong>{item.memberName}</strong><small className="block muted">{item.memberCode}</small></td>
            <td>{formatClubTime(item.checkedInAt)}</td><td>{item.method === 'DEMO_QR' ? 'QR mô phỏng' : 'Mã hội viên'}</td>
          </tr>)}</tbody>
        </table>
      </div>}
      {result.data && <Pager data={result.data} onPage={setPage} />}
    </section>
  )
}
