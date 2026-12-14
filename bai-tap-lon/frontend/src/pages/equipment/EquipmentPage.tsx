import { AlertTriangle, Archive, ArrowLeft, CalendarClock, Check, Pencil, Plus, Search, Wrench } from 'lucide-react'
import { useState, type FormEvent } from 'react'
import { Link, useLocation, useNavigate, useParams } from 'react-router-dom'
import { FormField } from '../../components/FormField'
import { Feedback, PageHeader, Pager, ResourceNotice, SelectField, formText } from '../../components/Operations'
import { useSession } from '../../contexts/SessionContext'
import { canManage } from '../../routes/coreAccess'
import { displayDate, displayMoney, formatClubTime } from '../../services/clubTime'
import { queryPath, useResource, type Page } from '../../services/coreApi'
import { EquipmentDialog, type EquipmentAction } from './EquipmentDialogs'
import { equipmentStatuses, equipmentTypes, workTypes, type Equipment, type MaintenanceRecord, type WorkStatus } from './equipmentTypes'

const path = '/quan-tri/thiet-bi'

const workStatuses: Record<WorkStatus, string> = {
  REPORTED: 'Chờ xử lý',
  SCHEDULED: 'Đã lên lịch',
  IN_PROGRESS: 'Đang thực hiện',
  COMPLETED: 'Hoàn thành',
  CANCELLED: 'Đã hủy',
}

const statusStyles = {
  AVAILABLE: 'ACTIVE',
  BROKEN: 'DISABLED',
  IN_MAINTENANCE: 'OPEN',
  RETIRED: 'ARCHIVED',
  REPORTED: 'OPEN',
  SCHEDULED: 'SCHEDULED',
  IN_PROGRESS: 'OPEN',
  COMPLETED: 'COMPLETED',
  CANCELLED: 'CANCELLED',
}

function EquipmentStatus({ value }: { value: Equipment['status'] | WorkStatus }) {
  const label = value in equipmentStatuses
    ? equipmentStatuses[value as Equipment['status']]
    : workStatuses[value as WorkStatus]
  return <span className="status-pill" data-status={statusStyles[value]}>{label}</span>
}

function DueIndicator() {
  return <span className="status-pill gap-1" data-status="OPEN"><AlertTriangle size={13} aria-hidden="true" /> Đến hạn</span>
}

function equipmentTypeName(type: string) {
  return Object.hasOwn(equipmentTypes, type) ? equipmentTypes[type] : type
}

export function EquipmentPage() {
  const { session } = useSession()
  const location = useLocation()
  const manages = Boolean(session && canManage(session.user))
  const [filters, setFilters] = useState({ q: '', type: '', status: '', maintenanceDueBefore: '' })
  const [page, setPage] = useState(1)
  const [editor, setEditor] = useState(false)
  const [notice, setNotice] = useState(() => {
    const state = location.state as { equipmentNotice?: string } | null
    return state?.equipmentNotice ?? ''
  })
  const equipment = useResource<Page<Equipment>>(queryPath('/equipment', { ...filters, page }), true)
  const customTypes = [...new Set([filters.type, ...(equipment.data?.data.map((item) => item.type) ?? [])])]
    .filter((type) => type && !Object.hasOwn(equipmentTypes, type))

  function search(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const form = new FormData(event.currentTarget)
    setFilters({
      q: formText(form, 'q'), type: formText(form, 'type'), status: formText(form, 'status'),
      maintenanceDueBefore: formText(form, 'maintenanceDueBefore'),
    })
    setPage(1)
  }

  return (
    <>
      <PageHeader title="Thiết bị" description="Theo dõi tình trạng máy tập, lịch bảo trì và lịch sử sửa chữa."
        action={manages && <button className="button-primary" type="button" onClick={() => setEditor(true)}><Plus size={17} aria-hidden="true" /> Thêm thiết bị</button>} />
      <Feedback success={notice} />
      <section className="panel operation-panel">
        <form className="filter-bar" onSubmit={search}>
          <FormField label="Tìm thiết bị" name="q" placeholder="Mã hoặc tên thiết bị" maxLength={160} />
          <SelectField label="Loại thiết bị" name="type">
            <option value="">Tất cả loại</option>
            {Object.entries(equipmentTypes).map(([value, label]) => <option key={value} value={value}>{label}</option>)}
            {customTypes.map((value) => <option key={value} value={value}>{value}</option>)}
          </SelectField>
          <SelectField label="Trạng thái" name="status">
            <option value="">Tất cả thiết bị hiện hành</option>
            {Object.entries(equipmentStatuses).map(([value, label]) => <option key={value} value={value}>{label}</option>)}
          </SelectField>
          <FormField label="Đến hạn chậm nhất ngày" name="maintenanceDueBefore" type="date" />
          <button className="button-secondary" type="submit"><Search size={16} aria-hidden="true" /> Lọc thiết bị</button>
        </form>
        <ResourceNotice {...equipment} empty={equipment.data?.data.length === 0 ? 'Không có thiết bị phù hợp.' : undefined} />
        {equipment.data && equipment.data.data.length > 0 && (
          <div className="table-wrap">
            <table className="data-table" aria-label="Danh sách thiết bị">
              <thead><tr>
                <th scope="col">Thiết bị</th><th scope="col">Loại thiết bị</th><th scope="col">Phòng</th>
                <th scope="col">Trạng thái</th><th scope="col">Bảo trì tiếp theo</th><th scope="col">Hồ sơ</th>
              </tr></thead>
              <tbody>{equipment.data.data.map((item) => (
                <tr key={item.id}>
                  <td><strong>{item.name}</strong><small className="mono muted block">{item.code}</small></td>
                  <td>{equipmentTypeName(item.type)}</td>
                  <td>{item.roomName ?? '—'}</td>
                  <td><EquipmentStatus value={item.status} /></td>
                  <td><div className="line-actions">{displayDate(item.nextMaintenanceOn)}{item.maintenanceDue && <DueIndicator />}</div></td>
                  <td><Link className="text-link" to={`${path}/${item.id}`} aria-label={`Xem hồ sơ ${item.name}`}>Xem hồ sơ</Link></td>
                </tr>
              ))}</tbody>
            </table>
          </div>
        )}
        {equipment.data && <Pager data={equipment.data} onPage={setPage} />}
      </section>
      {editor && <EquipmentDialog selection={{ kind: 'create' }} onClose={() => setEditor(false)}
        onSaved={(message) => { setNotice(message); setEditor(false); setPage(1); equipment.reload() }} />}
    </>
  )
}

export function EquipmentDetailPage() {
  const { id } = useParams<{ id: string }>()
  const { session } = useSession()
  const navigate = useNavigate()
  const manages = Boolean(session && canManage(session.user))
  const [selection, setSelection] = useState<EquipmentAction>()
  const [historyPage, setHistoryPage] = useState(1)
  const [notice, setNotice] = useState('')
  const detail = useResource<Equipment>(id ? `/equipment/${id}` : null)
  const history = useResource<Page<MaintenanceRecord>>(id
    ? queryPath(`/equipment/${id}/maintenance-records`, { page: historyPage }) : null, true)
  const item = detail.data
  const retired = item?.status === 'RETIRED'
  const undergoingMaintenance = item?.status === 'IN_MAINTENANCE'

  function saved(message: string) {
    if (selection?.kind === 'remove') {
      navigate(path, { replace: true, state: { equipmentNotice: message } })
      return
    }
    setSelection(undefined)
    setNotice(message)
    setHistoryPage(1)
    detail.reload()
    history.reload()
  }

  return (
    <>
      <Link className="back-link text-link" to={path}><ArrowLeft size={17} aria-hidden="true" /> Danh sách thiết bị</Link>
      <PageHeader title={item?.name ?? 'Chi tiết thiết bị'} description={item
        ? `${item.code} · ${equipmentTypeName(item.type)}` : undefined}
        action={item && !retired && <div className="line-actions">
          <button className="button-secondary" type="button" onClick={() => setSelection({ kind: 'fault', equipment: item })}>
            <AlertTriangle size={16} aria-hidden="true" /> Báo hỏng
          </button>
          {manages && !undergoingMaintenance && <button className="button-primary" type="button" onClick={() => setSelection({ kind: 'schedule', equipment: item })}>
            <CalendarClock size={16} aria-hidden="true" /> Lên lịch bảo trì
          </button>}
        </div>} />
      <Feedback success={notice} />
      <ResourceNotice {...detail} />
      {item && <div className="form-stack">
        <section className="panel operation-panel">
          <div className="section-heading">
            <h2><Wrench size={18} aria-hidden="true" /> Thông tin thiết bị</h2>
            {manages && !retired && <div className="line-actions">
              <button className="button-secondary" type="button" onClick={() => setSelection({ kind: 'edit', equipment: item })}>
                <Pencil size={15} aria-hidden="true" /> Sửa thiết bị
              </button>
              {!undergoingMaintenance && <button className="button-secondary danger-text" type="button" onClick={() => setSelection({ kind: 'remove', equipment: item })}>
                <Archive size={15} aria-hidden="true" /> Ngừng sử dụng
              </button>}
            </div>}
          </div>
          <dl className="profile-details">
            <div><dt>Trạng thái</dt><dd><EquipmentStatus value={item.status} /></dd></div>
            <div><dt>Phòng tập</dt><dd>{item.roomName ?? '—'}</dd></div>
            <div><dt>Ngày mua</dt><dd>{displayDate(item.purchasedOn)}</dd></div>
            <div><dt>Giá mua</dt><dd>{item.costVnd === null ? '—' : displayMoney(item.costVnd)}</dd></div>
            <div><dt>Bảo trì tiếp theo</dt><dd className="line-actions">{displayDate(item.nextMaintenanceOn)}{item.maintenanceDue && <DueIndicator />}</dd></div>
          </dl>
        </section>
        <section className="panel operation-panel">
          <div className="section-heading"><h2><CalendarClock size={18} aria-hidden="true" /> Lịch sử sửa chữa và bảo trì</h2></div>
          <ResourceNotice {...history} empty={history.data?.data.length === 0 ? 'Thiết bị chưa có báo hỏng hoặc phiếu bảo trì.' : undefined} />
          {history.data?.data.map((record) => (
            <MaintenanceRow key={record.id} record={record} onComplete={manages && !retired
              ? () => setSelection({ kind: 'complete', equipment: item, record }) : undefined} />
          ))}
          {history.data && <Pager data={history.data} onPage={setHistoryPage} />}
        </section>
      </div>}
      {selection && <EquipmentDialog selection={selection} onClose={() => setSelection(undefined)} onSaved={saved} />}
    </>
  )
}

function MaintenanceRow({ record, onComplete }: { record: MaintenanceRecord; onComplete?: () => void }) {
  const canComplete = record.status === 'SCHEDULED' || record.status === 'IN_PROGRESS'
  return (
    <article className="membership-row">
      <div>
        <h3>{workTypes[record.type]}</h3>
        <p>{record.type === 'FAULT' ? 'Ghi nhận' : 'Lịch hẹn'} {formatClubTime(record.scheduledAt)}</p>
        <p className="break-words">{record.description}</p>
        {record.estimatedCostVnd !== null && <p>Dự kiến {displayMoney(record.estimatedCostVnd)}</p>}
        {record.finishedAt && <p>Hoàn thành {formatClubTime(record.finishedAt)}</p>}
        {record.actualCostVnd !== null && <p>Chi phí thực tế {displayMoney(record.actualCostVnd)}</p>}
        {record.result && <p className="break-words">Kết quả: {record.result}</p>}
        {record.nextMaintenanceOn && <p>Bảo trì tiếp theo {displayDate(record.nextMaintenanceOn)}</p>}
      </div>
      <div className="line-actions">
        <EquipmentStatus value={record.status} />
        {onComplete && canComplete && <button className="button-primary" type="button" onClick={onComplete}><Check size={16} aria-hidden="true" /> Hoàn thành</button>}
      </div>
    </article>
  )
}
