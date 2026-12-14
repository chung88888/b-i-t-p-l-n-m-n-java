import { useId, useState, type FormEvent } from 'react'
import { FormField } from '../../components/FormField'
import { Dialog, Feedback, SelectField, formText } from '../../components/Operations'
import { useSession } from '../../contexts/SessionContext'
import type { Room } from '../../services/bookingTypes'
import { clubInputTime, toClubInstant, vietnamDate } from '../../services/clubTime'
import { mutate, queryPath, useResource, type Page } from '../../services/coreApi'
import { useFormAction } from '../auth/useFormAction'
import { equipmentTypes, type Equipment, type MaintenanceRecord } from './equipmentTypes'

export type EquipmentAction =
  | { kind: 'create' }
  | { kind: 'edit' | 'fault' | 'schedule' | 'remove'; equipment: Equipment }
  | { kind: 'complete'; equipment: Equipment; record: MaintenanceRecord }

const actionDetails = {
  create: { title: 'Thêm thiết bị', label: 'Thêm thiết bị', success: 'Đã thêm thiết bị.' },
  edit: { title: 'Sửa thiết bị', label: 'Lưu thay đổi', success: 'Đã cập nhật thiết bị.' },
  fault: { title: 'Báo thiết bị hỏng', label: 'Gửi báo hỏng', success: 'Đã ghi nhận thiết bị hỏng.' },
  schedule: { title: 'Lên lịch bảo trì', label: 'Lưu lịch bảo trì', success: 'Đã lên lịch bảo trì.' },
  complete: { title: 'Hoàn thành bảo trì', label: 'Xác nhận hoàn thành', success: 'Đã hoàn thành phiếu bảo trì.' },
  remove: { title: 'Ngừng sử dụng thiết bị', label: 'Xác nhận ngừng sử dụng', success: 'Đã ngừng sử dụng thiết bị.' },
}

const moneyPattern = '0|[1-9][0-9]{0,18}'

function optionalText(form: FormData, name: string) {
  return formText(form, name) || null
}

function optionalTime(form: FormData, name: string) {
  const value = formText(form, name)
  return value ? toClubInstant(value) : undefined
}

export function EquipmentDialog({ selection, onClose, onSaved }: {
  selection: EquipmentAction
  onClose: () => void
  onSaved: (notice: string) => void
}) {
  const { session, setSession } = useSession()
  const request = useFormAction(() => setSession(null))
  const [finishedAt, setFinishedAt] = useState('')
  const { kind } = selection
  const equipment = 'equipment' in selection ? selection.equipment : undefined
  const copy = actionDetails[kind]
  const now = clubInputTime(new Date().toISOString())
  const finishDate = finishedAt ? new Date(toClubInstant(finishedAt)) : new Date()
  const earliestNextDate = vietnamDate(new Date(finishDate.getTime() + 86_400_000))

  function save(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (!session) return
    const form = new FormData(event.currentTarget)
    const path = equipment ? `/equipment/${equipment.id}` : '/equipment'

    void request.submit(async () => {
      const token = session.accessToken
      switch (selection.kind) {
        case 'create':
        case 'edit':
          await mutate(token, path, kind === 'create' ? 'POST' : 'PATCH', {
            code: formText(form, 'code'),
            name: formText(form, 'name'),
            type: formText(form, 'type'),
            purchasedOn: optionalText(form, 'purchasedOn'),
            costVnd: optionalText(form, 'costVnd'),
            roomId: optionalText(form, 'roomId'),
            nextMaintenanceOn: optionalText(form, 'nextMaintenanceOn'),
          })
          break
        case 'fault':
          await mutate(token, `${path}/fault-reports`, 'POST', {
            description: formText(form, 'description'),
            reportedAt: optionalTime(form, 'reportedAt'),
          })
          break
        case 'schedule':
          await mutate(token, `${path}/maintenance-records`, 'POST', {
            type: formText(form, 'type'),
            scheduledAt: optionalTime(form, 'scheduledAt'),
            estimatedCostVnd: optionalText(form, 'estimatedCostVnd'),
            description: formText(form, 'description'),
          })
          break
        case 'complete':
          await mutate(token, `/maintenance-records/${selection.record.id}/completions`, 'POST', {
            finishedAt: optionalTime(form, 'finishedAt'),
            actualCostVnd: optionalText(form, 'actualCostVnd'),
            nextMaintenanceOn: optionalText(form, 'nextMaintenanceOn'),
            result: formText(form, 'result'),
          })
          break
        case 'remove':
          await mutate(token, path, 'DELETE')
      }
      onSaved(copy.success)
    })
  }

  return (
    <Dialog title={copy.title} close={onClose} locked={request.submitting}>
      <form className="form-stack" onSubmit={save}>
        <Feedback error={request.error} />
        {(kind === 'create' || kind === 'edit') && <EquipmentFields equipment={equipment} />}
        {kind === 'fault' && <>
          <TextArea label="Mô tả tình trạng hỏng" name="description" />
          <FormField label="Thời điểm báo hỏng" name="reportedAt" type="datetime-local" max={now}
            hint="Giờ Việt Nam. Để trống để ghi nhận thời điểm hiện tại." />
        </>}
        {kind === 'schedule' && <>
          <div className="field-grid">
            <SelectField label="Công việc" name="type" defaultValue={equipment?.status === 'BROKEN' ? 'REPAIR' : 'MAINTENANCE'}>
              <option value="MAINTENANCE">Bảo trì</option>
              <option value="REPAIR">Sửa chữa</option>
            </SelectField>
            <FormField label="Ngày giờ dự kiến" name="scheduledAt" type="datetime-local" min={now} defaultValue={now}
              required hint="Giờ Việt Nam." />
            <FormField label="Chi phí dự kiến (₫)" name="estimatedCostVnd" inputMode="numeric" pattern={moneyPattern} />
          </div>
          <TextArea label="Nội dung công việc" name="description" />
        </>}
        {kind === 'complete' && <>
          <div className="field-grid">
            <FormField label="Chi phí thực tế (₫)" name="actualCostVnd" inputMode="numeric" pattern={moneyPattern} />
            <FormField label="Ngày bảo trì tiếp theo" name="nextMaintenanceOn" type="date" min={earliestNextDate} />
            <FormField label="Thời điểm hoàn thành" name="finishedAt" type="datetime-local" max={now} value={finishedAt}
              onChange={(event) => setFinishedAt(event.currentTarget.value)}
              hint="Giờ Việt Nam. Để trống để dùng thời điểm hiện tại." />
          </div>
          <TextArea label="Kết quả thực hiện" name="result" />
        </>}
        {kind === 'remove' && <p>Ngừng sử dụng <strong>{equipment?.name}</strong>? Thiết bị sẽ rời danh sách đang sử dụng. Các phiếu bảo trì đã ghi vẫn có thể tra cứu.</p>}
        <button className="button-primary justify-self-start" type="submit" disabled={request.submitting}>
          {request.submitting ? 'Đang lưu…' : copy.label}
        </button>
      </form>
    </Dialog>
  )
}

function EquipmentFields({ equipment }: { equipment?: Equipment }) {
  const rooms = useResource<Page<Room>>(queryPath('/rooms', { pageSize: 100 }), true)
  const [roomId, setRoomId] = useState(equipment?.roomId ?? '')
  const activeRooms = rooms.data?.data.filter((room) => room.isActive) ?? []
  const knownType = !equipment || Object.hasOwn(equipmentTypes, equipment.type)
  const activeRoom = activeRooms.some((room) => room.id === equipment?.roomId)

  return <>
    <div className="field-grid">
      <FormField label="Mã thiết bị" name="code" defaultValue={equipment?.code} maxLength={48} required />
      <FormField label="Tên thiết bị" name="name" defaultValue={equipment?.name} maxLength={160} required />
      <SelectField label="Loại thiết bị" name="type" defaultValue={equipment?.type ?? ''} required>
        <option value="" disabled>Chọn loại thiết bị</option>
        {!knownType && equipment && <option value={equipment.type}>{equipment.type}</option>}
        {Object.entries(equipmentTypes).map(([value, label]) => <option key={value} value={value}>{label}</option>)}
      </SelectField>
      <SelectField label="Phòng tập" name="roomId" value={roomId} onChange={(event) => setRoomId(event.currentTarget.value)}>
        <option value="">Chưa phân phòng</option>
        {!activeRoom && equipment?.roomId && <option value={equipment.roomId}>{equipment.roomName ?? 'Phòng hiện tại'}</option>}
        {activeRooms.map((room) => <option key={room.id} value={room.id}>{room.name}</option>)}
      </SelectField>
      <FormField label="Ngày mua" name="purchasedOn" type="date" max={vietnamDate()} defaultValue={equipment?.purchasedOn ?? undefined} />
      <FormField label="Giá mua (₫)" name="costVnd" inputMode="numeric" pattern={moneyPattern} defaultValue={equipment?.costVnd ?? undefined} />
      <FormField label="Ngày bảo trì tiếp theo" name="nextMaintenanceOn" type="date" defaultValue={equipment?.nextMaintenanceOn ?? undefined} />
    </div>
    {rooms.loading && <p className="form-hint" role="status">Đang tải danh sách phòng tập…</p>}
    {rooms.error && <div className="line-actions"><Feedback error={rooms.error} /><button className="button-secondary" type="button" onClick={rooms.reload}>Tải lại phòng tập</button></div>}
  </>
}

function TextArea({ label, name }: { label: string; name: string }) {
  const id = useId()
  return (
    <div className="form-field">
      <label htmlFor={id}>{label}</label>
      <textarea className="min-h-24 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm" id={id}
        name={name} rows={4} maxLength={1000} required />
    </div>
  )
}
