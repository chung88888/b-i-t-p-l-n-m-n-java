import type { FormEvent } from 'react'
import { FormField } from '../../components/FormField'
import { Dialog, Feedback, formText, ResourceNotice, SelectField } from '../../components/Operations'
import { useSession } from '../../contexts/SessionContext'
import { classTypes, type GroupClass, type Room, type Trainer } from '../../services/bookingTypes'
import { clubInputTime, toClubInstant } from '../../services/clubTime'
import { mutate, useResource, type Page } from '../../services/coreApi'
import { useFormAction } from '../auth/useFormAction'

export function ClassEditor({ item, close, saved }: { item?: GroupClass; close: () => void; saved: (item: GroupClass) => void }) {
  const { session, setSession } = useSession()
  const action = useFormAction(() => setSession(null))
  const trainers = useResource<Page<Trainer>>('/trainers?pageSize=100', true)
  const rooms = useResource<Page<Room>>('/rooms?pageSize=100', true)

  function save(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (!session) return
    const form = new FormData(event.currentTarget)
    void action.submit(async () => saved(await mutate<GroupClass>(
      session.accessToken, item ? `/classes/${item.id}` : '/classes', item ? 'PATCH' : 'POST',
      {
        title: formText(form, 'title'), type: formText(form, 'type'), trainerId: formText(form, 'trainerId'), roomId: formText(form, 'roomId'),
        startAt: toClubInstant(formText(form, 'startAt')), endAt: toClubInstant(formText(form, 'endAt')), capacity: Number(form.get('capacity')),
      },
    )))
  }

  return (
    <Dialog title={item ? 'Sửa lớp tập' : 'Tạo lớp tập'} close={close}>
      <form className="form-stack" onSubmit={save}>
        <Feedback error={action.error} />
        <ResourceNotice {...trainers} />
        <ResourceNotice {...rooms} />
        <div className="field-grid">
          <FormField label="Tên lớp" name="title" maxLength={160} defaultValue={item?.title} required />
          <SelectField label="Loại lớp" name="type" defaultValue={item?.type ?? 'YOGA'}>{Object.entries(classTypes).map(([value, label]) => <option key={value} value={value}>{label}</option>)}</SelectField>
          <SelectField label="Huấn luyện viên" name="trainerId" key={trainers.data ? "trainers-ready" : "trainers-loading"} defaultValue={item?.trainerId ?? ''} required><option value="">Chọn huấn luyện viên</option>
            {trainers.data?.data.filter((row) => row.isActive).map((row) => <option key={row.id} value={row.id}>{row.fullName}</option>)}
          </SelectField>
          <SelectField label="Phòng tập" name="roomId" key={rooms.data ? "rooms-ready" : "rooms-loading"} defaultValue={item?.roomId ?? ''} required><option value="">Chọn phòng</option>
            {rooms.data?.data.filter((row) => row.isActive).map((row) => <option key={row.id} value={row.id}>{row.name} · {row.capacity} người</option>)}
          </SelectField>
          <FormField label="Bắt đầu (giờ Việt Nam)" name="startAt" type="datetime-local" required defaultValue={item && clubInputTime(item.startAt)} />
          <FormField label="Kết thúc (giờ Việt Nam)" name="endAt" type="datetime-local" required defaultValue={item && clubInputTime(item.endAt)} />
          <FormField label="Sức chứa" name="capacity" type="number" min="1" max="999" defaultValue={item?.capacity} required />
        </div>
        <button type="submit" className="button-primary justify-self-start" disabled={action.submitting}>Lưu lớp tập</button>
      </form>
    </Dialog>
  )
}
