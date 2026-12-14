import { useEffect, useId, useRef, type ComponentPropsWithoutRef, type ReactNode } from 'react'
import type { RequestError } from '../services/auth'
import type { Page } from '../services/coreApi'

export function PageHeader({ title, description, action }: { title: string; description?: string; action?: ReactNode }) {
  return (
    <header className="workspace-header operation-header">
      <div><h1>{title}</h1>{description && <p>{description}</p>}</div>
      {action}
    </header>
  )
}

export function ResourceNotice({ loading, error, reload, empty }: { loading: boolean; error?: RequestError; reload: () => void; empty?: string }) {
  if (loading) return <p className="resource-message" role="status">Đang tải dữ liệu…</p>
  if (error) return <div className="resource-message" role="alert"><p>{error.message}</p><button className="button-secondary mt-3" type="button" onClick={reload}>Thử lại</button></div>
  return empty ? <p className="resource-message">{empty}</p> : null
}

export function Feedback({ error, success }: { error?: RequestError | null; success?: string }) {
  if (error) return (
    <div className="notice" role="alert">
      <p>{error.message}</p>
      {Object.values(error.fields).flat().map((message, index) => <p key={index}>{message}</p>)}
    </div>
  )
  return success ? <p className="notice notice-success" role="status">{success}</p> : null
}

export function Pager<T>({ data, onPage }: { data: Page<T>; onPage: (page: number) => void }) {
  const { page, totalItems, totalPages } = data.pagination
  if (totalPages < 2 && page < 2) return null
  return (
    <nav className="line-actions pagination" aria-label="Phân trang">
      <span>Trang {page} / {Math.max(1, totalPages)} · {totalItems} kết quả</span>
      <button className="button-secondary" type="button" disabled={page <= 1} onClick={() => onPage(page - 1)}>Trang trước</button>
      <button className="button-secondary" type="button" disabled={page >= totalPages} onClick={() => onPage(page + 1)}>Trang sau</button>
    </nav>
  )
}

type SelectFieldProps = ComponentPropsWithoutRef<'select'> & { label: string }

export function SelectField({ label, children, ...input }: SelectFieldProps) {
  const id = useId()
  return <div className="form-field"><label htmlFor={id}>{label}</label><select {...input} id={id}>{children}</select></div>
}

export function Dialog({ title, children, close, locked = false }: { title: string; children: ReactNode; close: () => void; locked?: boolean }) {
  const element = useRef<HTMLDialogElement>(null)
  const id = useId()

  useEffect(() => {
    const dialog = element.current
    dialog?.showModal()
    return () => dialog?.close()
  }, [])

  return (
    <dialog ref={element} className="operation-dialog" aria-labelledby={id} onCancel={(event) => { event.preventDefault(); if (!locked) close() }}>
      <header><h2 id={id}>{title}</h2><button className="button-secondary" type="button" onClick={close} disabled={locked}>Đóng</button></header>
      {children}
    </dialog>
  )
}

const statusLabels: Record<string, string> = {
  ACTIVE: 'Hoạt động', DISABLED: 'Vô hiệu', ARCHIVED: 'Đã lưu trữ', PENDING_PAYMENT: 'Chờ thanh toán',
  PENDING: 'Chờ thanh toán', PREPARING: 'Đang chuẩn bị', READY: 'Sẵn sàng', FROZEN: 'Bảo lưu', EXPIRED: 'Hết hạn', CLOSED: 'Đã đóng', CANCELLED: 'Đã hủy', CONFIRMED: 'Đã xác nhận',
  ATTENDED: 'Đã tham dự', NO_SHOW: 'Vắng mặt', COMPLETED: 'Hoàn thành', SCHEDULED: 'Đã lên lịch',
  OPEN: 'Chờ thu', PARTIALLY_PAID: 'Đã thu một phần', PAID: 'Đã thanh toán', VOID: 'Đã hủy',
}

export function Status({ value }: { value: string }) {
  return <span className="status-pill" data-status={value}>{statusLabels[value] ?? value}</span>
}

export function formText(form: FormData, key: string) {
  return String(form.get(key) ?? '').trim()
}
