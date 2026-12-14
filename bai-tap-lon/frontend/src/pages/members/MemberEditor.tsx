import type { FormEvent } from 'react'
import { Dialog, Feedback, formText, SelectField } from '../../components/Operations'
import { FormField } from '../../components/FormField'
import { useSession } from '../../contexts/SessionContext'
import { mutate } from '../../services/coreApi'
import type { Member } from '../../services/coreTypes'
import { useFormAction } from '../auth/useFormAction'

export const genders = { FEMALE: 'Nữ', MALE: 'Nam', OTHER: 'Khác', UNDISCLOSED: 'Không tiết lộ' }

export function MemberEditor({ member, self = false, close, saved }: { member?: Member; self?: boolean; close: () => void; saved: (member: Member) => void }) {
  const { session, setSession } = useSession()
  const action = useFormAction(() => setSession(null))

  function save(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (!session) return
    const form = new FormData(event.currentTarget)
    const fullName = formText(form, 'fullName')
    const optional = ['birthDate', 'gender', 'phone', 'address', 'avatarUrl']
    if (!self) optional.push('email', 'notes')
    const values = Object.fromEntries(optional.map((name) => [name, formText(form, name) || null]))
    const status = formText(form, 'status')
    if (status) values.status = status
    void action.submit(async () => saved(await mutate<Member>(
      session.accessToken, member ? `/members/${member.id}` : '/members', member ? 'PATCH' : 'POST', { fullName, ...values },
    )))
  }

  return (
    <Dialog title={member ? 'Sửa hồ sơ' : 'Thêm hội viên'} close={close}>
      <form className="form-stack" onSubmit={save}>
        <Feedback error={action.error} />
        <div className="field-grid">
          <FormField label="Họ và tên" name="fullName" required maxLength={180} defaultValue={member?.fullName} />
          <FormField label="Điện thoại" name="phone" type="tel" maxLength={25} defaultValue={member?.phone ?? ''} />
          <FormField label="Ngày sinh" name="birthDate" type="date" defaultValue={member?.birthDate ?? ''} />
          <SelectField label="Giới tính" name="gender" defaultValue={member?.gender ?? ''}>
            <option value="">Chọn giới tính</option>
            {Object.entries(genders).map(([key, label]) => <option key={key} value={key}>{label}</option>)}
          </SelectField>
          {!self && <FormField label="Email liên hệ" name="email" type="email" maxLength={254} defaultValue={member?.email ?? ''} />}
          <FormField label="Địa chỉ" name="address" maxLength={500} defaultValue={member?.address ?? ''} />
          <FormField label="Đường dẫn ảnh đại diện" name="avatarUrl" type="url" maxLength={1000} defaultValue={member?.avatarUrl ?? ''} />
          {!self && <FormField label="Ghi chú" name="notes" maxLength={2000} defaultValue={member?.notes ?? ''} />}
          {!self && member && member.status !== 'ARCHIVED' &&
            <SelectField label="Trạng thái" name="status" defaultValue={member.status}>
              <option value="ACTIVE">Hoạt động</option><option value="DISABLED">Vô hiệu</option>
            </SelectField>}
        </div>
        <button className="button-primary justify-self-start" disabled={action.submitting} type="submit">{action.submitting ? 'Đang lưu…' : 'Lưu hồ sơ'}</button>
      </form>
    </Dialog>
  )
}
