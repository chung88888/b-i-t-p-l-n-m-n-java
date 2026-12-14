import { Plus, Search } from 'lucide-react'
import { useState, type FormEvent } from 'react'
import { useOutletContext, useSearchParams } from 'react-router-dom'
import { FormField } from '../../components/FormField'
import { Dialog, Feedback, formText, PageHeader, Pager, ResourceNotice, SelectField, Status } from '../../components/Operations'
import { useSession } from '../../contexts/SessionContext'
import type { UserSummary } from '../../services/auth'
import { displayDate, vietnamDate } from '../../services/clubTime'
import { mutate, queryPath, useResource, type Page } from '../../services/coreApi'
import { useFormAction } from '../auth/useFormAction'
import { AccountDirectory } from './AccountDirectory'
import { managedRoles, operationalRoles, roleLabels, type Employee, type StaffAccount } from './staffTypes'
import './administration.css'

export function EmployeesPage() {
  const profile = useOutletContext<UserSummary>()
  const [query, setQuery] = useSearchParams()
  const admin = profile.roles.includes('ADMIN')
  const accounts = query.get('tab') === 'tai-khoan'

  return <>
    <PageHeader title="Nhân viên" description="Quản lý hồ sơ làm việc, tài khoản đăng nhập và quyền tác vụ." />
    <nav className="record-tabs" aria-label="Quản trị nhân sự">
      <button type="button" aria-current={!accounts ? 'page' : undefined} onClick={() => setQuery({})}>Hồ sơ nhân viên</button>
      <button type="button" aria-current={accounts ? 'page' : undefined} onClick={() => setQuery({ tab: 'tai-khoan' })}>Tài khoản</button>
    </nav>
    {accounts ? <AccountDirectory admin={admin} /> : <EmployeeDirectory admin={admin} />}
  </>
}

function EmployeeDirectory({ admin }: { admin: boolean }) {
  const [page, setPage] = useState(1)
  const [filter, setFilter] = useState({ q: '', role: '', status: '' })
  const [editor, setEditor] = useState<Employee | 'new'>()
  const [archive, setArchive] = useState<Employee>()
  const [notice, setNotice] = useState('')
  const employees = useResource<Page<Employee>>(queryPath('/employees', { ...filter, page }), true)

  function search(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const form = new FormData(event.currentTarget)
    setFilter({ q: formText(form, 'q'), role: formText(form, 'role'), status: formText(form, 'status') })
    setPage(1)
  }

  function saved(message: string) {
    setEditor(undefined)
    setArchive(undefined)
    setNotice(message)
    employees.reload()
  }

  return <section className="panel operation-panel">
    <div className="section-heading"><h2>Hồ sơ nhân viên</h2>
      <button type="button" className="button-primary" onClick={() => setEditor('new')}><Plus size={17} aria-hidden="true" /> Thêm nhân viên</button>
    </div>
    <form className="filter-bar" onSubmit={search}>
      <FormField label="Tìm nhân viên" name="q" placeholder="Tên, mã, email hoặc số điện thoại" />
      <SelectField label="Vai trò" name="role"><option value="">Tất cả vai trò</option>
        {(admin ? operationalRoles : managedRoles).map((role) => <option key={role} value={role}>{roleLabels[role]}</option>)}
      </SelectField>
      <SelectField label="Trạng thái hồ sơ" name="status">
        <option value="">Hồ sơ chưa lưu trữ</option><option value="ACTIVE">Đang làm việc</option>
        <option value="INACTIVE">Ngừng làm việc</option><option value="ARCHIVED">Đã lưu trữ</option>
      </SelectField>
      <button type="submit" className="button-secondary"><Search size={17} aria-hidden="true" /> Tìm kiếm</button>
    </form>
    <Feedback success={notice} />
    <ResourceNotice {...employees} empty={employees.data?.data.length === 0 ? 'Không có hồ sơ nhân viên phù hợp.' : undefined} />
    {!!employees.data?.data.length && <div className="table-wrap"><table className="data-table admin-people-table">
      <thead><tr><th>Nhân viên</th><th>Vai trò và chức danh</th><th>Ngày vào làm</th><th>Hồ sơ</th><th>Thao tác</th></tr></thead>
      <tbody>{employees.data.data.map((employee) => <tr key={employee.id}>
        <td><div className="admin-people-main"><strong>{employee.fullName}</strong><small>{employee.code}</small><span>{employee.phone || employee.email}</span></div></td>
        <td><div className="admin-people-main"><strong>{employee.jobTitle || '—'}</strong>
          <div className="admin-people-labels">{employee.roles.map((role) => <span className="status-pill" key={role}>{roleLabels[role]}</span>)}</div>
        </div></td>
        <td>{displayDate(employee.hiredOn)}</td>
        <td><div className="admin-people-main">
          {employee.status === 'INACTIVE' ? <span className="status-pill" data-status="DISABLED">Ngừng làm việc</span>
            : <Status value={employee.status} />}
          {!employee.accountActive && <small>Đăng nhập đã bị vô hiệu</small>}
        </div></td>
        <td>{employee.status !== 'ARCHIVED' ? <div className="line-actions">
          <button type="button" className="button-secondary" onClick={() => setEditor(employee)}>Sửa hồ sơ</button>
          <button type="button" className="button-secondary danger-text" onClick={() => setArchive(employee)}>Lưu trữ</button>
        </div> : '—'}</td>
      </tr>)}</tbody>
    </table></div>}
    {employees.data && <Pager data={employees.data} onPage={setPage} />}
    {editor && <EmployeeEditor employee={editor === 'new' ? undefined : editor} close={() => setEditor(undefined)} saved={saved} />}
    {archive && <EmployeeEditor employee={archive} archive close={() => setArchive(undefined)} saved={saved} />}
  </section>
}

function EmployeeEditor({ employee, archive = false, close, saved }: {
  employee?: Employee; archive?: boolean; close: () => void; saved: (message: string) => void
}) {
  const { session, setSession } = useSession()
  const action = useFormAction(() => setSession(null))
  const [q, setQ] = useState('')
  const accounts = useResource<Page<StaffAccount>>(employee ? null : queryPath('/users', { q, pageSize: 50 }), true)
  const eligible = accounts.data?.data.filter((account) => account.roles.some((role) => operationalRoles.includes(role)))
  const title = archive ? 'Lưu trữ hồ sơ nhân viên' : employee ? 'Sửa hồ sơ nhân viên' : 'Thêm nhân viên'

  function save(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (!session) return
    const form = new FormData(event.currentTarget)
    const body = {
      code: formText(form, 'code'),
      phone: formText(form, 'phone') || null,
      jobTitle: formText(form, 'jobTitle') || null,
      hiredOn: formText(form, 'hiredOn'),
      status: formText(form, 'status'),
      ...(!employee && { userId: formText(form, 'userId') }),
    }
    void action.submit(async () => {
      await mutate(session.accessToken, employee ? `/employees/${employee.id}` : '/employees', archive ? 'DELETE' : employee ? 'PATCH' : 'POST', archive ? undefined : body)
      saved(archive ? 'Đã lưu trữ hồ sơ nhân viên.' : employee ? 'Đã cập nhật hồ sơ nhân viên.' : 'Đã thêm hồ sơ nhân viên.')
    })
  }

  return <Dialog title={title} close={close} locked={action.submitting}>
    <form className="form-stack" onSubmit={save}>
      <Feedback error={action.error} />
      {archive ? <p>Lưu trữ hồ sơ của <strong>{employee?.fullName}</strong>? Trạng thái đăng nhập được quản lý trong mục Tài khoản.</p> : <>
        {employee ? <p><strong>{employee.fullName}</strong> · {employee.email}</p> : <>
          <FormField label="Tìm tài khoản liên kết" placeholder="Tên hoặc email" value={q} onChange={(event) => setQ(event.target.value)} />
          <ResourceNotice {...accounts} empty={eligible?.length === 0 ? 'Không có tài khoản nhân sự phù hợp. Bạn có thể tạo tài khoản trong mục Tài khoản.' : undefined} />
          <SelectField label="Tài khoản liên kết" name="userId" required>
            <option value="">Chọn tài khoản nhân sự</option>
            {eligible?.map((account) => <option key={account.id} value={account.id}>{account.fullName} · {account.email}</option>)}
          </SelectField>
        </>}
        <div className="field-grid">
          <FormField label="Mã nhân viên" name="code" required maxLength={48} pattern="(?:[A-Za-z0-9_]|-){1,48}" defaultValue={employee?.code} />
          <FormField label="Điện thoại" name="phone" type="tel" maxLength={16} pattern={'\\+?[0-9]{8,15}'} defaultValue={employee?.phone ?? ''} />
          <FormField label="Chức danh" name="jobTitle" maxLength={120} defaultValue={employee?.jobTitle ?? ''} />
          <FormField label="Ngày vào làm" name="hiredOn" type="date" required max={vietnamDate()} defaultValue={employee?.hiredOn ?? vietnamDate()} />
          <SelectField label="Trạng thái hồ sơ" name="status" defaultValue={employee?.status ?? 'ACTIVE'}>
            <option value="ACTIVE">Đang làm việc</option><option value="INACTIVE">Ngừng làm việc</option>
          </SelectField>
        </div>
      </>}
      <button type="submit" className="button-primary justify-self-start" disabled={action.submitting}>{archive ? 'Xác nhận lưu trữ' : 'Lưu hồ sơ'}</button>
    </form>
  </Dialog>
}
