import { Plus, Search } from 'lucide-react'
import { useState, type FormEvent } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { FormField } from '../../components/FormField'
import { formText, PageHeader, Pager, ResourceNotice, SelectField, Status } from '../../components/Operations'
import { queryPath, useResource, type Page } from '../../services/coreApi'
import { displayDate } from '../../services/clubTime'
import type { Member, MembershipPlan } from '../../services/coreTypes'
import { MemberEditor } from './MemberEditor'

export function MembersPage() {
  const [filters, setFilters] = useState({ q: '', status: '', planId: '', sortBy: 'createdAt', sortOrder: 'desc' })
  const [page, setPage] = useState(1)
  const [editor, setEditor] = useState(false)
  const navigate = useNavigate()
  const result = useResource<Page<Member>>(queryPath('/members', { page, ...filters }), true)
  const plans = useResource<Page<MembershipPlan>>(queryPath('/membership-plans', { pageSize: 100 }), true)

  function search(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const form = new FormData(event.currentTarget)
    setFilters({ q: formText(form, 'q'), status: formText(form, 'status'), planId: formText(form, 'planId'), sortBy: formText(form, 'sortBy'), sortOrder: formText(form, 'sortOrder') })
    setPage(1)
  }

  return (
    <>
      <PageHeader title="Hội viên" description="Tìm hồ sơ, quản lý gói tập và theo dõi lịch sử hội viên." action={
        <button className="button-primary" type="button" onClick={() => setEditor(true)}><Plus size={17} /> Thêm hội viên</button>
      } />
      <section className="panel operation-panel">
        <form className="filter-bar" onSubmit={search}>
          <FormField name="q" label="Tìm hội viên" placeholder="Tên, mã hoặc số điện thoại" />
          <SelectField name="status" label="Trạng thái"><option value="">Tất cả hồ sơ hiện hành</option><option value="ACTIVE">Hoạt động</option><option value="DISABLED">Vô hiệu</option><option value="ARCHIVED">Đã lưu trữ</option></SelectField>
          <SelectField name="planId" label="Gói tập"><option value="">Tất cả gói</option>{plans.data?.data.map((plan) => <option key={plan.id} value={plan.id}>{plan.name}</option>)}</SelectField>
          <SelectField name="sortBy" label="Sắp xếp theo" defaultValue="createdAt"><option value="createdAt">Ngày tạo hồ sơ</option><option value="fullName">Họ tên</option><option value="code">Mã hội viên</option></SelectField>
          <SelectField name="sortOrder" label="Thứ tự" defaultValue="desc"><option value="desc">Giảm dần</option><option value="asc">Tăng dần</option></SelectField>
          <button className="button-secondary" type="submit"><Search size={17} /> Tìm kiếm</button>
        </form>
        <ResourceNotice {...result} empty={result.data?.data.length === 0 ? 'Không có hội viên phù hợp.' : undefined} />
        {result.data && result.data.data.length > 0 &&
          <div className="table-wrap">
            <table className="data-table">
              <thead><tr><th>Mã hội viên</th><th>Họ và tên</th><th>Liên hệ</th><th>Ngày đăng ký</th><th>Trạng thái</th><th scope="col">Hồ sơ</th></tr></thead>
              <tbody>{result.data.data.map((member) => (
                <tr key={member.id}><td className="mono">{member.code}</td><td><strong>{member.fullName}</strong></td><td>{member.phone || member.email || '—'}</td><td>{displayDate(member.registeredOn)}</td><td><Status value={member.status} /></td><td><Link className="text-link" to={`/quan-tri/hoi-vien/${member.id}`}>Xem hồ sơ</Link></td></tr>
              ))}</tbody>
            </table>
          </div>}
        {result.data && <Pager data={result.data} onPage={setPage} />}
      </section>
      {editor && <MemberEditor close={() => setEditor(false)} saved={(member) => navigate(`/quan-tri/hoi-vien/${member.id}`)} />}
    </>
  )
}
