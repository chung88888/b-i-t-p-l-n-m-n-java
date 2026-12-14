import { useState, type FormEvent } from 'react'
import { FormField } from '../../components/FormField'
import { Dialog, Feedback } from '../../components/Operations'
import { useSession } from '../../contexts/SessionContext'
import { formatClubTime } from '../../services/clubTime'
import { mutate } from '../../services/coreApi'
import { useFormAction } from '../auth/useFormAction'

type LinkCode = { code: string; expiresAt: string }

export function MemberAccountLink({ memberId, self, close }: { memberId: string; self: boolean; close: () => void }) {
  const { session, setSession, requireMemberRelogin } = useSession()
  const action = useFormAction(() => setSession(null))
  const [issued, setIssued] = useState<LinkCode>()

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (!session) return
    const code = String(new FormData(event.currentTarget).get('code') ?? '').trim()
    void action.submit(async () => {
      if (self) {
        await mutate(session.accessToken, '/auth/member-links', 'POST', { code })
        requireMemberRelogin()
      } else {
        setIssued(await mutate<LinkCode>(session.accessToken, `/members/${memberId}/account-link-codes`, 'POST'))
      }
    })
  }

  return <Dialog title={self ? 'Liên kết hồ sơ tại quầy' : 'Cấp mã liên kết hội viên'} close={close} locked={action.submitting}>
    {issued ? <div className="form-stack">
      <p>Mã dùng một lần. Hết hạn lúc {formatClubTime(issued.expiresAt)}.</p>
      <FormField label="Mã liên kết" value={issued.code} readOnly onFocus={(event) => event.currentTarget.select()} />
    </div> : <form className="form-stack" onSubmit={submit}>
      {self
        ? <><p>Nhập mã nhân viên đã cấp tại quầy. Sau khi liên kết, đăng nhập lại để xem gói và lịch sử của hồ sơ đó.</p>
          <FormField label="Mã liên kết" name="code" required maxLength={43} pattern="[A-Za-z0-9_\x2D]{43}" autoComplete="off" /></>
        : <p>Chỉ cấp mã sau khi đã đối chiếu danh tính và email hội viên tại quầy. Cấp lại sẽ thu hồi mã trước.</p>}
      <Feedback error={action.error} />
      <button className="button-primary justify-self-start" type="submit" disabled={action.submitting}>
        {self ? 'Xác nhận liên kết' : 'Đã xác minh, cấp mã'}
      </button>
    </form>}
  </Dialog>
}
