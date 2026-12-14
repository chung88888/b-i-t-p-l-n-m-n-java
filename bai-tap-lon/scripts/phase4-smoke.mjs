import assert from 'node:assert/strict'
import { randomUUID } from 'node:crypto'
import { setTimeout } from 'node:timers/promises'

const url = new URL(process.env.FITZONE_TEST_URL ?? 'http://127.0.0.1:8082')
assert.equal(url.hostname, '127.0.0.1', 'Use a disposable, local test database with sample_data.sql')
const password = 'FitZoneDemo!2026'
const runId = randomUUID().slice(0, 8)

async function request(method, path, { token, data, key, expected = 200 } = {}) {
  const response = await fetch(new URL(`/api/v1${path}`, url), {
    method,
    headers: {
      ...(token && { Authorization: `Bearer ${token}` }),
      ...(data && { 'Content-Type': 'application/json' }),
      ...(key && { 'Idempotency-Key': key }),
    },
    body: data ? JSON.stringify(data) : undefined,
    signal: AbortSignal.timeout(10_000),
  })
  const result = response.status === 204 ? undefined : await response.json()
  assert.equal(response.status, expected, `${method} ${path}: ${result?.error?.code ?? ''} ${result?.error?.message ?? ''}`)
  return result?.data ?? result?.error
}

async function signIn(email) {
  return request('POST', '/auth/login', { data: { email, password } })
}

const admin = (await signIn('admin@fitzone.example')).accessToken
const operator = (await signIn('staff@fitzone.example')).accessToken
const trainer = await signIn('trainer@fitzone.example')
const timezone = 'Asia/Ho_Chi_Minh'
const localDate = new Intl.DateTimeFormat('en-CA', { timeZone: timezone, dateStyle: 'short' })
const dayAhead = (days) => localDate.format(new Date(Date.now() + days * 86400_000))
const today = dayAhead(0)

async function pay(invoice, amountVnd, key, expected = 200, token = operator) {
  return request('POST', `/invoices/${invoice.id}/payments`, {
    token, key, data: { amountVnd, method: 'CASH' }, expected,
  })
}

const club = await request('GET', '/settings/club', { token: admin })
assert.equal(club.timezone, timezone)
await request('PATCH', '/settings/club', {
  token: admin, data: { openingHours: Array.from({ length: 7 }, (_, index) => ({
    weekday: index + 1, opensAt: '00:00', closesAt: '24:00',
  })) },
})
const member = await request('POST', '/members', {
  token: operator,
  data: { fullName: `Hội viên thử ${runId}`, email: `ops-${runId}@fitzone.example`, phone: '0912345678' },
  expected: 201,
})
const matching = await request('GET', `/members?q=${encodeURIComponent(member.code)}&pageSize=5`, { token: operator })
assert.ok(matching.some((entry) => entry.id === member.id))
const plans = await request('GET', '/membership-plans?pageSize=100', { token: operator })
const gym = plans.find((plan) => plan.code === 'GYM-1M')
assert.ok(gym)
const purchase = await request('POST', `/members/${member.id}/memberships`, {
  token: operator, expected: 201, data: { planId: gym.id },
})
assert.equal(purchase.membership.status, 'PENDING_PAYMENT')
const invoice = purchase.invoice
const transferData = { amountVnd: '100000', method: 'BANK_TRANSFER', reference: `BANK-${runId}` }
const firstPayment = await request('POST', `/invoices/${invoice.id}/payments`, {
  token: operator, key: randomUUID(), data: transferData,
})
const duplicateTransfer = await request('POST', `/invoices/${invoice.id}/payments`, {
  token: operator, key: randomUUID(), data: transferData, expected: 409,
})
assert.equal(duplicateTransfer.code, 'PAYMENT_REFERENCE_EXISTS')
assert.equal(firstPayment.invoiceStatus, 'PARTIALLY_PAID')
assert.equal((await request('GET', `/member-memberships/${purchase.membership.id}`, { token: operator })).status, 'PENDING_PAYMENT')
const key = randomUUID()
const remainder = (BigInt(invoice.totalVnd) - 100000n).toString()
const settled = await Promise.all([pay(invoice, remainder, key), pay(invoice, remainder, key)])
assert.equal(settled[0].id, settled[1].id, 'A retried payment records only one transaction')
assert.equal(settled[1].invoiceStatus, 'PAID')
assert.equal((await pay(invoice, '1', key, 409)).code, 'IDEMPOTENCY_CONFLICT')
assert.equal((await request('GET', `/member-memberships/${purchase.membership.id}`, { token: operator })).status, 'ACTIVE')
const history = await request('GET', `/members/${member.id}/payments`, { token: operator })
assert.equal(history.length, 2)
const debts = await request('GET', `/debts?memberId=${member.id}`, { token: operator })
assert.equal(debts.find((entry) => entry.invoiceId === invoice.id).balanceVnd, '0')
console.log('PASS CRM create/search, partial payment, concurrent idempotency, activation and debt')

if (!process.argv.includes('--finance-only')) {
  const membershipId = purchase.membership.id
  const checkinData = { credential: member.code, method: 'MEMBER_CODE' }
  const checkinKey = randomUUID()
  const checkin = await request('POST', '/checkins', {
    token: operator, key: checkinKey, data: checkinData, expected: 201,
  })
  const replay = await request('POST', '/checkins', {
    token: operator, key: checkinKey, data: checkinData, expected: 201,
  })
  assert.equal(replay.id, checkin.id)
  assert.equal((await request('POST', '/checkins', {
    token: operator, key: randomUUID(), data: { credential: 'FIT-DEMO-003', method: 'MEMBER_CODE' }, expected: 409,
  })).code, 'MEMBERSHIP_EXPIRED')
  await request('PATCH', `/members/${member.id}`, { token: operator, data: { status: 'DISABLED' } })
  assert.equal((await request('POST', '/checkins', {
    token: operator, key: randomUUID(), data: checkinData, expected: 409,
  })).code, 'MEMBER_INACTIVE')
  await request('PATCH', `/members/${member.id}`, { token: operator, data: { status: 'ACTIVE' } })
  const checkins = await request('GET', `/members/${member.id}/checkins`, { token: operator })
  assert.ok(checkins.some((entry) => entry.id === checkin.id))
  const freeze = await request('POST', `/member-memberships/${membershipId}/freezes`, {
    token: operator, expected: 201, data: { startOn: today, endOnExclusive: dayAhead(2), reason: 'Kiểm thử bảo lưu' },
  })
  assert.equal((await request('POST', '/checkins', {
    token: operator, key: randomUUID(), data: checkinData, expected: 409,
  })).code, 'MEMBERSHIP_FROZEN')
  await request('POST', `/member-memberships/${membershipId}/freezes/${freeze.id}/resumptions`, {
    token: operator, data: { resumedOn: today, reason: 'Kiểm thử tiếp tục' },
  })
  const resumed = await request('GET', `/member-memberships/${membershipId}`, { token: operator })
  assert.equal(resumed.status, 'ACTIVE')
  const renewal = await request('POST', `/member-memberships/${membershipId}/renewals`, {
    token: operator, expected: 201, data: { planId: gym.id },
  })
  await pay(renewal.invoice, renewal.invoice.totalVnd, randomUUID())
  const renewed = await request('GET', `/member-memberships/${renewal.membership.id}`, { token: operator })
  assert.equal(renewed.startsOn, resumed.endsOnExclusive)
  await request('POST', `/member-memberships/${membershipId}/freezes`, {
    token: operator, expected: 409, data: { startOn: dayAhead(1), endOnExclusive: dayAhead(3), reason: 'Trùng kỳ kế tiếp' },
  })
  const upgrade = await request('POST', `/member-memberships/${membershipId}/upgrades`, {
    token: operator, expected: 201, data: { targetPlanId: plans.find((plan) => plan.code === 'GYM-3M').id },
  })
  assert.equal((await pay(upgrade.invoice, '100000', randomUUID(), 409)).code, 'PAYMENT_FULL_AMOUNT_REQUIRED')
  assert.equal((await request('GET', `/invoices/${upgrade.invoice.id}`, { token: operator })).paidVnd, '0')
  await pay(upgrade.invoice, upgrade.invoice.totalVnd, randomUUID())
  assert.equal((await request('GET', `/member-memberships/${membershipId}`, { token: operator })).status, 'CLOSED')
  const recipient = await request('POST', '/members', {
    token: operator, data: { fullName: `Hội viên nhận gói ${runId}` }, expected: 201,
  })
  const transferred = await request('POST', `/member-memberships/${upgrade.membership.id}/transfers`, {
    token: operator, data: { targetMemberId: recipient.id, reason: 'Kiểm thử chuyển quyền tập' }, expected: 201,
  })
  assert.equal(transferred.memberId, recipient.id)
  assert.equal(transferred.status, 'ACTIVE')
  const cancellation = await request('POST', `/members/${member.id}/memberships`, {
    token: operator, data: { planId: plans.find((plan) => plan.code === 'GYM-6M').id }, expected: 201,
  })
  await request('POST', `/member-memberships/${cancellation.membership.id}/cancellations`, {
    token: operator, data: { reason: 'Kiểm thử hủy chưa thu' },
  })
  assert.equal((await request('GET', `/invoices/${cancellation.invoice.id}`, { token: operator })).status, 'VOID')
  console.log('PASS renewal, upgrade, transfer and unpaid cancellation, with history intact')

  const memberEmail = `book-${runId}@fitzone.example`
  const account = await request('POST', '/auth/register', {
    expected: 201, data: { fullName: `Hội viên đặt lịch ${runId}`, email: memberEmail, phone: '0912345679', password },
  })
  const accountToken = (await signIn(memberEmail)).accessToken
  const phoneUpdate = await request('PATCH', `/members/${account.memberId}`, {
    token: accountToken, data: { phone: '0912345680' },
  })
  assert.equal(phoneUpdate.phone, '0912345680')
  await request('GET', `/members/${member.id}`, { token: accountToken, expected: 404 })

  async function buyPlan(code) {
    const plan = plans.find((entry) => entry.code === code)
    const created = await request('POST', `/members/${account.memberId}/memberships`, {
      token: accountToken, expected: 201, data: { planId: plan.id },
    })
    await pay(created.invoice, created.invoice.totalVnd, randomUUID())
    return created.membership
  }
  await buyPlan('COMBO-1M')
  const qr = await request('POST', `/members/${account.memberId}/checkin-credentials`, {
    token: accountToken, expected: 201,
  })
  await request('POST', '/checkins', {
    token: operator, key: randomUUID(), data: { credential: qr.qrPayload, method: 'DEMO_QR' }, expected: 201,
  })
  await request('POST', '/checkins', {
    token: operator, key: randomUUID(), data: { credential: qr.qrPayload, method: 'DEMO_QR' }, expected: 409,
  })
  console.log('PASS check-in by code, replay, expired/frozen/inactive denial and one-time QR')

  const temporaryPlan = await request('POST', '/membership-plans', {
    token: admin, expected: 201,
    data: { code: `PLAN-${runId}`, name: 'Gói kiểm thử', serviceCodes: ['GYM'], durationValue: 7,
      durationUnit: 'DAY', priceVnd: '73000', accessWindows: [{ weekday: 3, opensAt: '06:15', closesAt: '23:30' }] },
  })
  assert.equal(temporaryPlan.accessWindows[0].opensAt, '06:15')
  assert.equal((await request('PATCH', `/membership-plans/${temporaryPlan.id}`, {
    token: admin, data: { name: 'Gói kiểm thử cập nhật' },
  })).name, 'Gói kiểm thử cập nhật')
  await request('DELETE', `/membership-plans/${temporaryPlan.id}`, { token: admin, expected: 204 })
  assert.equal((await request('DELETE', `/membership-plans/${gym.id}`, { token: admin, expected: 409 })).code, 'DEPENDENT_RECORDS')
  console.log('PASS plan create/update/delete and linked-plan retention')

  const pt = await buyPlan('PT-8')
  const room = await request('POST', '/rooms', {
    token: admin, expected: 201, data: { code: `T-${runId}`, name: 'Phòng kiểm thử', capacity: 2 },
  })
  const startMs = Date.now() + 18_000
  const iso = (delta) => new Date(startMs + delta).toISOString()
  await request('POST', `/trainers/${trainer.user.trainerId}/work-schedules`, {
    token: admin, expected: 201, data: { startAt: iso(-5000), endAt: iso(8000) },
  })
  const yoga = await request('POST', '/classes', {
    token: admin, expected: 201,
    data: { title: 'Yoga kiểm thử', type: 'YOGA', trainerId: trainer.user.trainerId, roomId: room.id,
      startAt: iso(0), endAt: iso(3500), capacity: 1 },
  })
  const yogaBooking = await request('POST', `/classes/${yoga.id}/bookings`, { token: accountToken, expected: 201 })
  const bookedAgain = await request('POST', `/classes/${yoga.id}/bookings`, { token: accountToken, expected: 201 })
  assert.equal(bookedAgain.id, yogaBooking.id)
  await request('POST', '/pt-sessions', {
    token: accountToken, expected: 409,
    data: { trainerId: trainer.user.trainerId, roomId: room.id, startAt: iso(0), endAt: iso(3000) },
  })
  const ptBooking = await request('POST', '/pt-sessions', {
    token: accountToken, expected: 201,
    data: { trainerId: trainer.user.trainerId, roomId: room.id, startAt: iso(3500), endAt: iso(7000) },
  })
  const before = await request('GET', `/member-memberships/${pt.id}`, { token: accountToken })
  assert.equal(before.reservedPtSessions, 1)
  await setTimeout(Math.max(0, startMs + 4000 - Date.now()))
  const attended = await request('POST', `/class-bookings/${yogaBooking.id}/attendance`, {
    token: trainer.accessToken, data: { status: 'ATTENDED' },
  })
  assert.equal(attended.status, 'ATTENDED')
  for (const _attempt of [1, 2]) {
    const completed = await request('POST', `/pt-sessions/${ptBooking.id}/attendance`, {
      token: trainer.accessToken, data: { status: 'COMPLETED' },
    })
    assert.equal(completed.status, 'COMPLETED')
  }
  const after = await request('GET', `/member-memberships/${pt.id}`, { token: accountToken })
  assert.equal(after.reservedPtSessions, 0)
  assert.equal(after.remainingPtSessions, before.remainingPtSessions - 1)
  console.log('PASS Yoga booking and trainer attendance, overlap rejection, PT completion consumes one credit')
}
