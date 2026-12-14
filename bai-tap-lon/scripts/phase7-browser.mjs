import assert from 'node:assert/strict'
import { randomUUID } from 'node:crypto'
import { setTimeout } from 'node:timers/promises'

const browserUrl = new URL(process.env.FITZONE_BROWSER_URL ?? 'http://127.0.0.1:5178')
const apiUrl = new URL(process.env.FITZONE_TEST_URL ?? 'http://127.0.0.1:8086')
assert.equal(browserUrl.hostname, '127.0.0.1', 'Use a local Vite instance connected to a disposable, seeded MySQL schema.')
assert.equal(apiUrl.hostname, '127.0.0.1', 'Use a local API instance connected to a disposable, seeded MySQL schema.')
assert.notEqual(browserUrl.port, '5173', 'Use the disposable test Vite instance.')
const { chromium } = await import(process.env.FITZONE_PLAYWRIGHT_MODULE ?? 'playwright')
const browser = await chromium.launch({ headless: true })
const suffix = randomUUID().slice(0, 8)
const timezone = 'Asia/Ho_Chi_Minh'
const demoPassword = process.env.FITZONE_DEMO_PASSWORD ?? 'FitZoneDemo!2026'
const errors = []
const heading = (page, name) => page.getByRole('heading', { name, exact: true })
const button = (page, name) => page.getByRole('button', { name, exact: true })
const label = (page, name) => page.getByLabel(name, { exact: true })
const dialog = (page) => page.getByRole('dialog')

async function request(method, path, { token, data, expected = 200 } = {}) {
  const response = await fetch(new URL('/api/v1' + path, apiUrl), {
    method,
    headers: {
      ...(token && { Authorization: `Bearer ${token}` }),
      ...(data && { 'Content-Type': 'application/json' }),
    },
    body: data ? JSON.stringify(data) : undefined,
    signal: AbortSignal.timeout(10_000),
  })
  const body = response.status === 204 ? undefined : await response.json()
  assert.equal(response.status, expected, `${method} ${path}: ${body?.error?.code ?? ''} ${body?.error?.message ?? ''}`)
  return body?.data ?? body?.error
}

function apiLogin(email) {
  return request('POST', '/auth/login', { data: { email, password: demoPassword } })
}

async function openPage(viewport) {
  const page = await browser.newPage({ viewport })
  page.setDefaultTimeout(14_000)
  page.on('pageerror', (error) => errors.push(error.message))
  await page.goto(browserUrl.href)
  return page
}

async function login(page, email, path) {
  await label(page, 'Email').fill(email)
  await label(page, 'Mật khẩu').fill(demoPassword)
  await button(page, 'Đăng nhập').click()
  await page.waitForURL((url) => url.pathname === path)
}

async function navigation(page) {
  const menu = button(page, 'Menu')
  if ((page.viewportSize()?.width ?? 1440) <= 980) {
    await menu.click()
    return page.getByRole('dialog', { name: 'Menu FITZONE' }).getByRole('navigation')
  }
  return page.getByRole('navigation', { name: 'Không gian làm việc' })
}

async function go(page, name) {
  await (await navigation(page)).getByRole('link', { name, exact: true }).click()
}

async function checkRole(page, role, { path, present, absent }) {
  await login(page, `${role}@fitzone.example`, path)
  const nav = await navigation(page)
  for (const name of present) await nav.getByRole('link', { name, exact: true }).waitFor()
  for (const name of absent) assert.equal(await nav.getByRole('link', { name, exact: true }).count(), 0, `${role} sees ${name}`)
  if (await page.getByRole('dialog', { name: 'Menu FITZONE' }).isVisible()) await page.keyboard.press('Escape')
  assert.equal(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth), true, `${role} viewport overflow`)
  console.log(`PASS role ${role} and navigation at ${page.viewportSize()?.width}px`)
}

function courseRow(page, title) {
  return page.getByRole('article').filter({ hasText: title })
}

async function createAtCRM(page, fullName) {
  await go(page, 'Hội viên')
  await button(page, 'Thêm hội viên').click()
  await label(dialog(page), 'Họ và tên').fill(fullName)
  await label(dialog(page), 'Điện thoại').fill('0917212912')
  const created = page.waitForResponse((response) => response.request().method() === 'POST' && new URL(response.url()).pathname === '/api/v1/members')
  await button(dialog(page), 'Lưu hồ sơ').click()
  const response = await created
  assert.equal(response.status(), 201, 'Create CRM profile')
  await heading(page, fullName).waitFor()
  return (await response.json()).data
}

async function searchInCRM(page, filter, fullName) {
  await go(page, 'Hội viên')
  await label(page, 'Tìm hội viên').fill(filter)
  await button(page, 'Tìm kiếm').click()
  const row = page.getByRole('row').filter({ hasText: fullName })
  await row.getByRole('link', { name: 'Xem hồ sơ', exact: true }).click()
  await heading(page, fullName).waitFor()
}

async function purchase(page, plan) {
  await button(page, 'Gói đã đăng ký').click()
  await button(page, 'Đăng ký gói').click()
  await label(dialog(page), 'Chọn gói tập').selectOption(plan.id)
  const purchase = page.waitForResponse((response) =>
    response.request().method() === 'POST' && /^\/api\/v1\/members\/\d+\/memberships$/.test(new URL(response.url()).pathname))
  await button(dialog(page), 'Xác nhận').click()
  const response = await purchase
  assert.equal(response.status(), 201, 'Purchase plan')
  await courseRow(page, plan.name).getByText('Chờ thanh toán', { exact: true }).waitFor()
  return (await response.json()).data
}

async function collectPayment(page, plan, expectedInvoiceId, partialAmount) {
  const row = courseRow(page, plan.name)
  await button(row, 'Thu tiền').click()
  if (partialAmount) await label(dialog(page), 'Số tiền nhận (₫)').fill(partialAmount)
  const payment = page.waitForResponse((response) => response.request().method() === 'POST' &&
    new URL(response.url()).pathname === `/api/v1/invoices/${expectedInvoiceId}/payments`)
  await button(dialog(page), 'Xác nhận đã nhận tiền').click()
  const response = await payment
  assert.equal(response.status(), 200, 'Collect payment')
  const paid = (await response.json()).data
  assert.equal(paid.invoiceStatus, partialAmount ? 'PARTIALLY_PAID' : 'PAID')
  await row.getByText(partialAmount ? 'Chờ thanh toán' : 'Hoạt động', { exact: true }).waitFor()
  return paid
}

async function captureCheckin(page, payload, method) {
  await label(page, 'Cách check-in').selectOption(method)
  await label(page, method === 'MEMBER_CODE' ? 'Mã hội viên' : 'Nội dung mã QR').fill(payload)
  const recorded = page.waitForResponse((response) =>
    response.request().method() === 'POST' && new URL(response.url()).pathname === '/api/v1/checkins')
  await button(page, 'Ghi nhận check-in').click()
  const response = await recorded
  assert.equal(response.status(), 201)
  await page.getByRole('status').filter({ hasText: 'Đã check-in' }).waitFor()
  return (await response.json()).data
}

const clubDay = new Intl.DateTimeFormat('en-CA', { timeZone: timezone, year: 'numeric', month: '2-digit', day: '2-digit' })
const clubClock = new Intl.DateTimeFormat('en-GB', { timeZone: timezone, hour: '2-digit', minute: '2-digit', hourCycle: 'h23' })
const inputTime = (epoch) => `${clubDay.format(epoch)}T${clubClock.format(epoch)}`
const iso = (epoch) => new Date(epoch).toISOString()
const waitForStart = (epoch) => setTimeout(Math.max(0, epoch + 1500 - Date.now()))

try {
  await request('GET', '/health')
  const [admin, operator, trainer] = await Promise.all([
    apiLogin('admin@fitzone.example'), apiLogin('staff@fitzone.example'), apiLogin('trainer@fitzone.example'),
  ])
  const adminToken = admin.accessToken
  const staffToken = operator.accessToken
  const trainerId = trainer.user.trainerId
  const [adminPage, managerPage, staff, trainerPage, yogaMember] = await Promise.all([
    openPage({ width: 1440, height: 900 }),
    openPage({ width: 768, height: 1024 }),
    openPage({ width: 1280, height: 800 }),
    openPage({ width: 1440, height: 900 }),
    openPage({ width: 390, height: 844 }),
  ])
  // A rate limit applies to repeated demo logins, so checks share this single role session each.
  await checkRole(adminPage, 'admin', { path: '/quan-tri', present: ['Báo cáo', 'Tài chính', 'Yêu cầu mật khẩu'], absent: ['Hồ sơ của tôi'] })
  await checkRole(managerPage, 'manager', { path: '/quan-tri', present: ['Báo cáo', 'Thiết bị'], absent: ['Hồ sơ của tôi'] })
  await checkRole(staff, 'staff', { path: '/quan-tri', present: ['Hội viên', 'Check-in tại quầy'], absent: ['Báo cáo', 'Yêu cầu mật khẩu'] })
  await checkRole(trainerPage, 'trainer', { path: '/huan-luyen-vien', present: ['Ca làm của tôi', 'Lịch PT'], absent: ['Hội viên', 'Tài chính'] })
  await checkRole(yogaMember, 'member', { path: '/hoi-vien', present: ['Hồ sơ của tôi', 'Thực đơn'], absent: ['Báo cáo', 'Hội viên'] })

  const plans = await request('GET', '/membership-plans?pageSize=100', { token: staffToken })
  const gym = plans.find((plan) => plan.code === 'GYM-1M')
  const ptPlan = plans.find((plan) => plan.code === 'PT-8')
  assert.ok(gym && ptPlan)

  const stored = await createAtCRM(staff, `Hội viên trình duyệt ${suffix}`)
  await searchInCRM(staff, stored.code, stored.fullName)
  const purchaseGym = await purchase(staff, gym)
  const today = clubDay.format(Date.now())
  const revenuePath = `/reports/revenue?from=${today}&to=${today}&groupBy=DAY`
  const membershipRevenue = async () => {
    const report = await request('GET', revenuePath, { token: adminToken })
    return BigInt(report.breakdown.find((entry) => entry.type === 'MEMBERSHIP')?.totalVnd ?? '0')
  }
  const beforePayments = await membershipRevenue()
  const partialAmount = '100000'
  const partial = await collectPayment(staff, gym, purchaseGym.invoice.id, partialAmount)
  const balance = (BigInt(purchaseGym.invoice.totalVnd) - BigInt(partialAmount)).toString()
  assert.equal(partial.balanceVnd, balance)
  async function currentDebt() {
    const rows = await request('GET', `/debts?memberId=${stored.id}`, { token: staffToken })
    const debt = rows.find((entry) => entry.invoiceId === purchaseGym.invoice.id)
    assert.ok(debt, 'Gym payment must have a debt record')
    return debt
  }
  const openDebt = await currentDebt()
  assert.equal(openDebt.status, 'OPEN')
  assert.equal(openDebt.balanceVnd, balance)
  assert.equal(await membershipRevenue() - beforePayments, BigInt(partialAmount))

  await collectPayment(staff, gym, purchaseGym.invoice.id)
  const settledDebt = await currentDebt()
  assert.equal(settledDebt.status, 'SETTLED')
  assert.equal(settledDebt.balanceVnd, '0')
  assert.equal(await membershipRevenue() - beforePayments, BigInt(purchaseGym.invoice.totalVnd))
  console.log('PASS E2E-06 UI partial settlement → debt balance and confirmed revenue → full settlement')
  await go(staff, 'Check-in tại quầy')
  const entry = await captureCheckin(staff, stored.code, 'MEMBER_CODE')
  assert.equal(entry.memberId, stored.id)
  await staff.getByRole('row').filter({ hasText: stored.code }).waitFor()
  await go(yogaMember, 'Check-in của tôi')
  await button(yogaMember, 'Tạo mã check-in').click()
  const qr = yogaMember.locator('.credential-block code')
  await qr.waitFor()
  await captureCheckin(staff, (await qr.textContent()).trim(), 'DEMO_QR')
  const memberCheckins = await request('GET', `/members/${stored.id}/checkins`, { token: staffToken })
  assert.equal(memberCheckins.filter((item) => item.id === entry.id).length, 1)
  console.log('PASS E2E-01 UI staff CRM → Gym purchase → payment → check-in by code and member QR')

  const ptMember = await openPage({ width: 390, height: 844 })
  const ptEmail = `browser-pt-${suffix}@fitzone.example`
  const ptName = `Hội viên PT ${suffix}`
  await ptMember.getByRole('link', { name: 'Đăng ký hội viên', exact: true }).click()
  await label(ptMember, 'Họ và tên').fill(ptName)
  await label(ptMember, 'Email').fill(ptEmail)
  await label(ptMember, 'Số điện thoại').fill('0927212913')
  await label(ptMember, 'Mật khẩu').fill(demoPassword)
  await button(ptMember, 'Tạo tài khoản').click()
  await ptMember.waitForURL('**/dang-nhap')
  await login(ptMember, ptEmail, '/hoi-vien')
  await go(ptMember, 'Hồ sơ của tôi')
  const purchasePt = await purchase(ptMember, ptPlan)
  await searchInCRM(staff, ptName, ptName)
  await button(staff, 'Gói đã đăng ký').click()
  await collectPayment(staff, ptPlan, purchasePt.invoice.id)

  // Create only the timing fixture through the API. Members and the trainer perform bookings and attendance through the browser.
  const room = await request('POST', '/rooms', { token: adminToken, expected: 201, data: {
    code: `B-${suffix}`, name: `Phòng kiểm thử trình duyệt ${suffix}`, capacity: 4,
  } })
  const recentShifts = await request('GET', `/trainers/${trainerId}/work-schedules?pageSize=100`, { token: adminToken })
  const activeShifts = recentShifts.filter((shift) => shift.status === 'ACTIVE').map((shift) => ({
    start: Date.parse(shift.startAt), end: Date.parse(shift.endAt),
  })).sort((a, b) => a.start - b.start)
  let anchor = Date.now()
  const shiftLength = 193_000
  for (const shift of activeShifts) {
    if (shift.end <= anchor + 4000 || shift.start >= anchor + shiftLength) continue
    if (shift.start <= anchor + 4000 && shift.end >= anchor + shiftLength) break
    // A previous test might have left a short, active shift. Use a later window to keep both fixtures independent.
    anchor = shift.end + 1000
  }
  const shiftStart = anchor + 4000
  const yogaStart = anchor + 48_000
  const ptStart = anchor + 68_000
  const shiftEnd = anchor + shiftLength
  const covers = activeShifts.some((shift) => shift.start <= shiftStart && shift.end >= shiftEnd)
  if (!covers) {
    await request('POST', `/trainers/${trainerId}/work-schedules`, { token: adminToken, expected: 201, data: {
      startAt: iso(shiftStart), endAt: iso(shiftEnd),
    } })
  }
  const title = `Yoga trình duyệt ${suffix}`
  await request('POST', '/classes', { token: adminToken, expected: 201, data: {
    title, type: 'YOGA', trainerId, roomId: room.id, startAt: iso(yogaStart),
    endAt: iso(ptStart), capacity: 4,
  } })

  await go(yogaMember, 'Lớp tập')
  await courseRow(yogaMember, title).getByRole('link', { name: 'Xem lớp', exact: true }).click()
  await button(yogaMember, 'Đăng ký lớp').click()
  await button(dialog(yogaMember), 'Xác nhận đăng ký').click()
  await yogaMember.getByRole('status').filter({ hasText: 'Đã đăng ký lớp tập' }).waitFor()
  await go(yogaMember, 'Lịch của tôi')
  await courseRow(yogaMember, title).getByText('Đã xác nhận', { exact: true }).waitFor()

  await go(ptMember, 'Lịch PT')
  await label(ptMember, 'Huấn luyện viên').selectOption(trainerId)
  await label(ptMember, 'Từ (giờ Việt Nam)').fill(inputTime(anchor))
  await label(ptMember, 'Đến (giờ Việt Nam)').fill(inputTime(shiftEnd + 80_000))
  await label(ptMember, 'Thời lượng (phút)').fill('1')
  const availabilityResponse = ptMember.waitForResponse((response) =>
    response.request().method() === 'GET' && new URL(response.url()).pathname === `/api/v1/trainers/${trainerId}/availability`)
  await button(ptMember, 'Tìm lịch').click()
  const availability = await availabilityResponse
  assert.equal(availability.status(), 200)
  const slot = (await availability.json()).data.find((item) => Date.parse(item.startAt) === ptStart)
  assert.ok(slot, 'Booking fixture must yield the PT slot starting just after Yoga')
  assert.ok(Date.parse(slot.endAt) - Date.parse(slot.startAt) > 60_000, 'Fixture window must exceed selected duration')
  const moment = new Intl.DateTimeFormat('vi-VN', { timeZone: timezone, dateStyle: 'short', timeStyle: 'short' })
  await button(ptMember.locator('.slot-grid'), `${moment.format(ptStart)} – ${moment.format(ptStart + 60_000)}`).click()
  const bookingResponse = ptMember.waitForResponse((response) => response.request().method() === 'POST' &&
    new URL(response.url()).pathname === '/api/v1/pt-sessions')
  await button(dialog(ptMember), 'Xác nhận đặt PT').click()
  const booking = await bookingResponse
  assert.equal(booking.status(), 201)
  for (const interval of [booking.request().postDataJSON(), (await booking.json()).data]) {
    assert.equal(Date.parse(interval.endAt) - Date.parse(interval.startAt), 60_000, 'Exactly the selected PT duration must be booked')
  }
  await ptMember.getByRole('status').filter({ hasText: 'Đã đặt lịch PT.' }).waitFor()
  const before = await request('GET', `/member-memberships/${purchasePt.membership.id}`, { token: staffToken })
  assert.equal(before.reservedPtSessions, 1)
  assert.equal(before.remainingPtSessions, 8)
  console.log('PASS PT request and persisted slot both match the selected 60 seconds')

  await go(trainerPage, 'Lớp tập')
  await courseRow(trainerPage, title).getByRole('link', { name: 'Xem lớp', exact: true }).click()
  const yogaName = await yogaMember.locator('.workspace-user span').textContent()
  const yogaBooking = courseRow(trainerPage, yogaName)
  await yogaBooking.getByText('Đã xác nhận', { exact: true }).waitFor()
  assert.ok(Date.now() < yogaStart, 'Open the class detail before its start to verify live attendance controls')
  assert.equal(await button(yogaBooking, 'Tham dự').count(), 0)
  await waitForStart(yogaStart)
  await button(yogaBooking, 'Tham dự').click()
  await button(dialog(trainerPage), 'Xác nhận').click()
  await yogaBooking.getByText('Đã tham dự', { exact: true }).waitFor()

  await go(trainerPage, 'Lịch PT')
  const training = courseRow(trainerPage, ptName)
  await training.getByText('Đã xác nhận', { exact: true }).waitFor()
  assert.ok(Date.now() < ptStart, 'Open the PT list before its start to verify live completion controls')
  assert.equal(await button(training, 'Hoàn thành').count(), 0)

  await go(yogaMember, 'Lớp tập')
  await heading(yogaMember, 'Lớp tập').waitFor()
  await go(yogaMember, 'Lịch của tôi')
  await courseRow(yogaMember, title).getByText('Đã tham dự', { exact: true }).waitFor()
  console.log('PASS E2E-02 UI member Yoga reservation → assigned trainer live attendance → member sees attendance')

  await waitForStart(ptStart)
  await button(training, 'Hoàn thành').click()
  await button(dialog(trainerPage), 'Xác nhận').click()
  await training.getByText('Hoàn thành', { exact: true }).waitFor()
  await go(ptMember, 'Hồ sơ của tôi')
  await button(ptMember, 'Gói đã đăng ký').click()
  await courseRow(ptMember, ptPlan.name).getByText('7 buổi PT còn lại · 0 đã giữ', { exact: true }).waitFor()
  const after = await request('GET', `/member-memberships/${purchasePt.membership.id}`, { token: staffToken })
  assert.equal(after.remainingPtSessions, before.remainingPtSessions - 1)
  assert.equal(after.reservedPtSessions, 0)
  console.log('PASS E2E-03 UI PT purchase/payment → exact-duration slot reservation → trainer live completion → exactly one PT credit consumed')
  assert.deepEqual(errors, [], 'Uncaught browser runtime errors')
} catch (error) {
  for (const context of browser.contexts()) for (const page of context.pages()) {
    const alerts = await page.getByRole('alert').allTextContents().catch(() => [])
    if (alerts.length) console.error(new URL(page.url()).pathname, alerts)
  }
  throw error
} finally {
  await browser.close()
}
