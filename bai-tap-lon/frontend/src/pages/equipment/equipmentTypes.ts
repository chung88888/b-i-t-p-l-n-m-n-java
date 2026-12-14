export type EquipmentStatus = 'AVAILABLE' | 'BROKEN' | 'IN_MAINTENANCE' | 'RETIRED'
export type WorkStatus = 'REPORTED' | 'SCHEDULED' | 'IN_PROGRESS' | 'COMPLETED' | 'CANCELLED'
export type WorkType = 'FAULT' | 'MAINTENANCE' | 'REPAIR'

export type Equipment = {
  id: string
  code: string
  name: string
  type: string
  purchasedOn: string | null
  costVnd: string | null
  status: EquipmentStatus
  nextMaintenanceOn: string | null
  roomId: string | null
  roomName: string | null
  maintenanceDue: boolean
}

export type MaintenanceRecord = {
  id: string
  equipmentId: string
  type: WorkType
  status: WorkStatus
  scheduledAt: string
  finishedAt: string | null
  estimatedCostVnd: string | null
  actualCostVnd: string | null
  description: string
  result: string | null
  nextMaintenanceOn: string | null
}

export const equipmentTypes: Record<string, string> = {
  TREADMILL: 'Máy chạy bộ',
  CHEST_PRESS: 'Máy tập ngực',
  LEG_PRESS: 'Máy tập chân',
  LAT_PULLDOWN: 'Máy kéo xô',
  WEIGHTS: 'Tạ',
  YOGA_MAT: 'Thảm Yoga',
  OTHER: 'Thiết bị khác',
}

export const equipmentStatuses: Record<EquipmentStatus, string> = {
  AVAILABLE: 'Sẵn sàng',
  BROKEN: 'Đang hỏng',
  IN_MAINTENANCE: 'Đang bảo trì',
  RETIRED: 'Ngừng sử dụng',
}

export const workTypes: Record<WorkType, string> = {
  FAULT: 'Báo hỏng',
  MAINTENANCE: 'Bảo trì',
  REPAIR: 'Sửa chữa',
}
