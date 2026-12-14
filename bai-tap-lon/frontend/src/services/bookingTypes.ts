export type Trainer = {
  id: string; code: string; fullName: string; phone?: string; email?: string; specialties: string[]
  yearsExperience: number; salaryVnd?: string; commissionRate?: number; isActive: boolean; userId?: string
}

export type Room = { id: string; code: string; name: string; capacity: number; isActive: boolean }
export type TimeSlot = { startAt: string; endAt: string }
export type WorkSchedule = TimeSlot & { id: string; status: string }

export type GroupClass = TimeSlot & {
  id: string; title: string; type: string; trainerId: string; trainerName: string; roomId: string
  roomName: string; capacity: number; bookedCount: number; status: string
}

export type Booking = TimeSlot & {
  id: string; memberId: string; memberName: string; trainerId: string; trainerName: string; status: string
  classId?: string; roomId?: string; membershipId: string; title?: string; type?: string
}

export const classTypes: Record<string, string> = { YOGA: 'Yoga', GROUP_GYM: 'Gym nhóm', ZUMBA: 'Zumba', BOXING: 'Boxing' }
