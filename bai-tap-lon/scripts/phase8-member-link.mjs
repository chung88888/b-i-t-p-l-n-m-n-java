import assert from 'node:assert/strict'
import { randomUUID } from 'node:crypto'

const api = new URL(process.env.FITZONE_TEST_URL ?? 'http://127.0.0.1:8088')
assert.equal(api.hostname, '127.0.0.1')
assert.ok(!['8080', '5173'].includes(api.port), 'Use a disposable seeded MySQL schema')
const password = process.env.FITZONE_DEMO_PASSWORD ?? 'FitZoneDemo!2026'
const tag = randomUUID().slice(0, 8)

async function request(method, path, { token, body, expected = 200, key } = {}) {
  const response = await fetch(new URL('/api/v1' + path, api), {
    method,
    headers: {
      ...(token && { Authorization: 'Bearer ' + token }),
      ...(key && { 'Idempotency-Key': key }),
      ...(body && { 'Content-Type': 'application/json' }),
    },
    body: body ? JSON.stringify(body) : undefined,
    signal: AbortSignal.timeout(12_000),
  })
  const result = response.status === 204 ? null : await response.json()
  assert.equal(response.status, expected, `${method} ${path}: ${result?.error?.code ?? ''}`)
  return result?.data ?? result?.error
}

const login = (email) => request('POST', '/auth/login', { body: { email, password } })
const create = (token, body) => request('POST', '/members', { token, body, expected: 201 })
const issue = (token, memberId, expected = 201) =>
  request('POST', `/members/${memberId}/account-link-codes`, { token, expected })
const redeem = (token, code, expected = 204) =>
  request('POST', '/auth/member-links', { token, body: { code }, expected })

const { accessToken: staff } = await login('staff@fitzone.example')
const email = `claim-${tag}@fitzone.example`
const details = { fullName: `Hội viên liên kết ${tag}`, email, phone: '0918283961' }
const original = await create(staff, details)
const user = await request('POST', '/auth/register', { body: { ...details, password }, expected: 201 })
const { accessToken: member } = await login(email)
assert.notEqual(user.memberId, original.id)
const oldCode = await issue(staff, original.id)
const code = await issue(staff, original.id)
assert.notEqual(oldCode.code, code.code)
await redeem(member, oldCode.code, 422)
await issue(member, original.id, 403)
const { accessToken: unrelated } = await login('member@fitzone.example')
await redeem(unrelated, code.code, 422)

const plans = await request('GET', '/membership-plans?pageSize=100', { token: staff })
const gym = plans.find((plan) => plan.code === 'GYM-1M')
const buy = (memberId) => request('POST', `/members/${memberId}/memberships`, {
  token: staff, body: { planId: gym.id }, expected: 201,
})
const purchase = await buy(original.id)
await request('POST', `/invoices/${purchase.invoice.id}/payments`, {
  token: staff, key: randomUUID(), body: { amountVnd: purchase.invoice.totalVnd, method: 'CASH' },
})
await redeem(member, code.code)
await request('GET', '/auth/me', { token: member, expected: 401 })
const active = await login(email)
assert.equal(active.user.memberId, original.id)
const dashboard = await request('GET', '/dashboard/member', { token: active.accessToken })
assert.equal(dashboard.memberId, original.id)
assert.ok(dashboard.memberships.some((plan) => plan.id === purchase.membership.id))
const archived = await request('GET', `/members/${user.memberId}`, { token: staff })
assert.equal(archived.status, 'ARCHIVED')
const { accessToken: admin } = await login('admin@fitzone.example')
const trainers = await request('GET', '/trainers?pageSize=100', { token: admin })
const trainer = trainers.find((item) => item.isActive)
assert.ok(trainer)
const startsOn = new Intl.DateTimeFormat('en-CA', { timeZone: 'Asia/Ho_Chi_Minh', dateStyle: 'short' }).format(new Date())
assert.equal((await request('POST', `/trainers/${trainer.id}/assignments`, {
  token: admin, body: { memberId: user.memberId, startsOn }, expected: 409,
})).code, 'MEMBER_INACTIVE')
await redeem(active.accessToken, code.code, 422)
await issue(staff, original.id, 409)

const otherDetails = { ...details, email: `has-data-${tag}@fitzone.example` }
const otherOriginal = await create(staff, otherDetails)
const otherUser = await request('POST', '/auth/register', { body: { ...otherDetails, password }, expected: 201 })
await buy(otherUser.memberId)
const registered = await login(otherDetails.email)
const pending = await issue(staff, otherOriginal.id)
assert.equal((await redeem(registered.accessToken, pending.code, 409)).code, 'MEMBER_LINK_REVIEW_REQUIRED')
assert.equal((await request('GET', '/auth/me', { token: registered.accessToken })).memberId, otherUser.memberId)
console.log('PASS CRM claim: scope, stale/used code, wrong email, payment/history, revoke, and existing records protected')
