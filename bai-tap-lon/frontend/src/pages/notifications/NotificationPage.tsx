import { Bell, Check } from 'lucide-react'
import { useState } from 'react'
import { Feedback, PageHeader, Pager, ResourceNotice } from '../../components/Operations'
import { useSession } from '../../contexts/SessionContext'
import { formatClubTime } from '../../services/clubTime'
import { mutate, queryPath, useResource, type Page } from '../../services/coreApi'
import { useFormAction } from '../auth/useFormAction'

type Notice = { id: string; title: string; message: string; createdAt: string; readAt: string | null }

export function NotificationPage() {
  const [page, setPage] = useState(1)
  const [unread, setUnread] = useState(false)
  const { session, setSession } = useSession()
  const action = useFormAction(() => setSession(null))
  const notices = useResource<Page<Notice>>(queryPath('/notifications', { page, isRead: unread ? false : null }), true)

  function mark(id: string, isRead: boolean) {
    if (!session) return
    void action.submit(async () => {
      await mutate(session.accessToken, `/notifications/${id}`, 'PATCH', { isRead })
      notices.reload()
    })
  }

  return <>
    <PageHeader title="Thông báo" description="Cập nhật lịch tập, đơn món và công việc liên quan đến tài khoản." />
    <section className="panel operation-panel">
      <div className="section-heading"><h2><Bell size={19} /> Hộp thư</h2>
        <label className="line-actions"><input type="checkbox" checked={unread} onChange={(event) => {
          setUnread(event.target.checked); setPage(1)
        }} /> Chỉ xem chưa đọc</label>
      </div>
      <Feedback error={action.error} />
      <ResourceNotice {...notices} empty={notices.data?.data.length === 0 ? 'Bạn chưa có thông báo phù hợp.' : undefined} />
      {notices.data?.data.map((notice) => <article className="schedule-row" key={notice.id}>
        <div><h3 className="font-semibold">{notice.title}{!notice.readAt && <span className="status-pill ml-2">Chưa đọc</span>}</h3>
          <p>{notice.message}</p><small className="muted">{formatClubTime(notice.createdAt)}</small></div>
        <button className="button-secondary" type="button" onClick={() => mark(notice.id, !notice.readAt)} disabled={action.submitting}>
          {!notice.readAt && <Check size={15} />} {notice.readAt ? 'Đánh dấu chưa đọc' : 'Đánh dấu đã đọc'}
        </button>
      </article>)}
      {notices.data && <Pager data={notices.data} onPage={setPage} />}
    </section>
  </>
}
