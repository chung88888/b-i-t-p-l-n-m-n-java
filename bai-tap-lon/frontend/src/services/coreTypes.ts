export type Member = {
  id: string
  code: string
  fullName: string
  birthDate: string | null
  gender: string | null
  phone: string | null
  email: string | null
  address: string | null
  registeredOn: string
  status: 'ACTIVE' | 'DISABLED' | 'ARCHIVED'
  avatarUrl: string | null
  notes: string | null
  accountLinked: boolean
}

export type HealthRecord = {
  id: string
  measuredAt: string
  heightCm: number | null
  weightKg: number | null
  bodyFatPercent: number | null
  muscleMassKg: number | null
  healthNotes: string | null
  healthStatus: string | null
}

export type AccessWindow = { weekday: number; opensAt: string; closesAt: string }
export type MembershipPlan = {
  id: string
  code: string
  name: string
  description: string | null
  serviceCodes: string[]
  durationValue: number
  durationUnit: 'DAY' | 'MONTH'
  ptSessions: number | null
  priceVnd: string
  accessWindows: AccessWindow[]
  isActive: boolean
}

export type Invoice = {
  id: string
  code: string
  totalVnd: string
  paidVnd: string
  balanceVnd: string
  status: string
}

export type Membership = {
  id: string
  memberId: string
  planId: string
  planName?: string
  status: string
  startsOn: string
  endsOnExclusive: string
  remainingPtSessions: number | null
  reservedPtSessions: number | null
  invoice?: Invoice | null
  canCancelUnpaid?: boolean
  freezes?: { id: string; startOn: string; endOnExclusive: string; resumedOn?: string | null }[]
}

export type MembershipEvent = {
  id: string
  type: string
  effectiveOn: string
  createdAt: string
  reason?: string | null
}

export type Checkin = {
  id: string
  memberId: string
  membershipId: string
  memberCode: string
  memberName: string
  checkedInAt: string
  method: 'MEMBER_CODE' | 'DEMO_QR'
}
