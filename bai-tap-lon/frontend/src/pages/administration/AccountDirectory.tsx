import { Plus, Search } from 'lucide-react'
import { useState, type FormEvent } from 'react'
import { FormField } from '../../components/FormField'
import { Dialog, Feedback, formText, Pager, ResourceNotice, SelectField, Status } from '../../components/Operations'
import { useSession } from '../../contexts/SessionContext'
import type { Role } from '../../services/auth'
import { mutate, queryPath, useResource, type Page } from '../../services/coreApi'
import { useFormAction } from '../auth/useFormAction'
import { StaffGrantDialog } from './StaffGrantDialog'
import { managedRoles, operationalRoles, roleLabels, type StaffAccount } from './staffTypes'

export function AccountDirectory({ admin }: { admin: boolean }) {
  const [page, setPage] = useState(1)
  const [filter, setFilter] = useState({ q: '', role: '', isActive: '' })
  const [edit, setEdit] = useState<StaffAccount | 'new'>()
  const [grants, setGrants] = useState<StaffAccount>()
  const [notice, setNotice] = useState('')
  const filterRoles: Role[] = admin ? [...operationalRoles, 'MEMBER'] : managedRoles
  const accounts = useResource<Page<StaffAccount>>(queryPath('/users', { ...filter, page }), true)

  function search(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const form = new FormData(event.currentTarget)
    setFilter({ q: formText(form, 'q'), role: formText(form, 'role'), isActive: formText(form, 'isActive') })
    setPage(1)
  }

  return <section className="panel operation-panel">
    <div className="section-heading"><h2>Tài khoản và vai trò</h2>
      <button type="button" className="button-primary" onClick={() => setEdit('new')}><Plus size={17} aria-hidden="true" /> Tạo tài khoản</button>
    </div>
    <form className="filter-bar" onSubmit={search}>
      <FormField label="Tìm tài khoản" name="q" placeholder="Tên hoặc email" />
      <SelectField label="Vai trò" name="role"><option value="">Tất cả vai trò</option>
        {filterRoles.map((role) => <option key={role} value={role}>{roleLabels[role]}</option>)}
      </SelectField>
      <SelectField label="Trạng thái tài khoản" name="isActive"><option value="">Tất cả trạng thái</option><option value="true">Hoạt động</option><option value="false">Vô hiệu</option></SelectField>
      <button type="submit" className="button-secondary"><Search size={17} aria-hidden="true" /> Tìm kiếm</button>
    </form>
    <Feedback success={notice} />
    <ResourceNotice {...accounts} empty={accounts.data?.data.length === 0 ? 'Không có tài khoản phù hợp.' : undefined} />
    {!!accounts.data?.data.length && <div className="table-wrap"><table className="data-table admin-people-table">
      <thead><tr><th>Tài khoản</th><th>Vai trò</th><th>Trạng thái</th><th>Thao tác</th></tr></thead>
      <tbody>{accounts.data.data.map((account) => <tr key={account.id}>
        <td><div className="admin-people-main"><strong>{account.fullName}</strong><small>{account.email}</small></div></td>
        <td><div className="admin-people-labels">{account.roles.map((role) => <span className="status-pill" key={role}>{roleLabels[role]}</span>)}</div></td>
        <td><Status value={account.isActive ? 'ACTIVE' : 'DISABLED'} /></td>
        <td><div className="line-actions">
          <button type="button" className="button-secondary" onClick={() => setEdit(account)}>Sửa tài khoản</button>
          {account.roles.includes('STAFF') && <button type="button" className="button-secondary" onClick={() => setGrants(account)}>Quyền tác vụ</button>}
        </div></td>
      </tr>)}</tbody>
    </table></div>}
    {accounts.data && <Pager data={accounts.data} onPage={setPage} />}
    {edit && <AccountEditor admin={admin} account={edit === 'new' ? undefined : edit} close={() => setEdit(undefined)} saved={() => {
      setNotice(edit === 'new' ? 'Đã tạo tài khoản.' : 'Đã cập nhật tài khoản.')
      setEdit(undefined)
      if (edit === 'new') setPage(1)
      accounts.reload()
    }} />}
    {grants && <StaffGrantDialog admin={admin} account={grants} close={() => setGrants(undefined)} />}
  </section>
}

function AccountEditor({ account, admin, close, saved }: { account?: StaffAccount; admin: boolean; close: () => void; saved: () => void }) {
  const { session, setSession } = useSession()
  const action = useFormAction(() => setSession(null))
  const [validation, setValidation] = useState('')
  const allowed = admin ? operationalRoles : managedRoles
  const protectedAdmin = account?.id === session?.user.id && account?.roles.includes('ADMIN')
  const isMember = account?.roles.includes('MEMBER')

  function save(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (!session) return
    const form = new FormData(event.currentTarget)
    const roles = form.getAll('roles').map(String)
    if (isMember) roles.push('MEMBER')
    if (protectedAdmin) roles.push('ADMIN')
    if (roles.length === 0) {
      setValidation('Vui lòng chọn ít nhất một vai trò.')
      return
    }
    setValidation('')
    const fullName = formText(form, 'fullName')
    const body = account
      ? { fullName, roles, isActive: protectedAdmin ? account.isActive : form.get('active') === 'on' }
      : { fullName, email: formText(form, 'email'), password: String(form.get('password') ?? ''), roles }
    void action.submit(async () => {
      await mutate(session.accessToken, account ? `/users/${account.id}` : '/users', account ? 'PATCH' : 'POST', body)
      saved()
    })
  }

  return <Dialog title={account ? 'Sửa tài khoản' : 'Tạo tài khoản nhân sự'} close={close} locked={action.submitting}>
    <form className="form-stack" onSubmit={save}>
      <Feedback error={action.error} />
      {validation && <p className="notice" role="alert">{validation}</p>}
      <div className="field-grid">
        <FormField label="Họ và tên" name="fullName" maxLength={180} required defaultValue={account?.fullName} />
        <FormField label="Email đăng nhập" name="email" type="email" maxLength={254} readOnly={Boolean(account)} defaultValue={account?.email} required />
        {!account && <FormField label="Mật khẩu khởi tạo" name="password" type="password" required minLength={8} maxLength={72} autoComplete="new-password" />}
      </div>
      <fieldset disabled={action.submitting}>
        <legend>Vai trò tài khoản</legend>
        <div className="admin-role-list mt-2">
          {allowed.map((role) => <label key={role} className="checkbox-label"><input type="checkbox" name="roles" value={role} defaultChecked={account?.roles.includes(role)} disabled={protectedAdmin && role === 'ADMIN'} /> {roleLabels[role]}</label>)}
          {isMember && <label className="checkbox-label"><input type="checkbox" checked disabled readOnly /> Hội viên</label>}
        </div>
      </fieldset>
      {account && <label className="checkbox-label"><input name="active" type="checkbox" defaultChecked={account.isActive} disabled={protectedAdmin || action.submitting} /> Cho phép đăng nhập</label>}
      {protectedAdmin && <p className="admin-people-hint">Vai trò quản trị và trạng thái đăng nhập của tài khoản đang dùng được giữ nguyên.</p>}
      <button type="submit" className="button-primary justify-self-start" disabled={action.submitting}>{account ? 'Lưu tài khoản' : 'Tạo tài khoản'}</button>
    </form>
  </Dialog>
}
