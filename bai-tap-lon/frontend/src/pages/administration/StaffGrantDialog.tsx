import { useState, type FormEvent } from 'react'
import { Dialog, Feedback, ResourceNotice } from '../../components/Operations'
import { useSession } from '../../contexts/SessionContext'
import { api, bearer } from '../../services/auth'
import { useResource } from '../../services/coreApi'
import { useFormAction } from '../auth/useFormAction'
import type { StaffAccount } from './staffTypes'

const rights = [
  ['CHECKIN_WRITE', 'Ghi nhận check-in'],
  ['PAYMENTS_CONFIRM', 'Xác nhận thanh toán'],
  ['POS_WRITE', 'Bán hàng tại quầy'],
  ['INVENTORY_WRITE', 'Nhập và xuất kho'],
  ['FOOD_ORDERS_MANAGE', 'Xử lý đơn đồ ăn'],
  ['HEALTH_RECORDS_WRITE', 'Ghi chỉ số InBody'],
] as const

type Grants = { userId: string; grants: string[] }

export function StaffGrantDialog({ account, admin, close }: { account: StaffAccount; admin: boolean; close: () => void }) {
  const grants = useResource<Grants>(`/users/${account.id}/staff-task-grants`)
  const { session, setSession } = useSession()
  const action = useFormAction(() => setSession(null))
  const [notice, setNotice] = useState('')
  const editable = admin && account.isActive

  function save(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (!session || !editable) return
    const fields = new FormData(event.currentTarget)
    void action.submit(async () => {
      await api.put(`/users/${account.id}/staff-task-grants`, { grants: fields.getAll('grant') }, bearer(session.accessToken))
      setNotice('Đã lưu quyền tác vụ.')
      grants.reload()
    })
  }

  return <Dialog title={`Quyền tác vụ · ${account.fullName}`} close={close} locked={action.submitting}>
    <div className="form-stack">
      <ResourceNotice {...grants} />
      <Feedback error={action.error} success={notice} />
      {grants.data && <form className="form-stack" onSubmit={save}>
        <fieldset disabled={!editable || action.submitting}>
          <legend>Quyền tại quầy</legend>
          <div className="admin-role-list mt-3">{rights.map(([key, name]) => <label className="checkbox-label" key={key}>
            <input type="checkbox" name="grant" value={key} defaultChecked={grants.data?.grants.includes(key)} /> {name}
          </label>)}</div>
        </fieldset>
        {editable && <><p className="admin-people-hint">Khi quyền thay đổi, nhân viên cần đăng nhập lại.</p>
          <button type="submit" className="button-primary justify-self-start" disabled={action.submitting}>Lưu quyền tác vụ</button></>}
        {!admin && <p className="admin-people-hint">Chỉ quản trị viên có quyền thay đổi các tác vụ này.</p>}
        {admin && !account.isActive && <p className="admin-people-hint">Mở lại tài khoản trước khi đổi quyền tác vụ.</p>}
      </form>}
    </div>
  </Dialog>
}
