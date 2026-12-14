import assert from 'node:assert/strict'
import { randomUUID } from 'node:crypto'

const origin = new URL(process.env.FITZONE_BROWSER_URL ?? 'http://127.0.0.1:5182')
assert.equal(origin.hostname, '127.0.0.1')
assert.ok(!['8080', '5173'].includes(origin.port), 'Use a disposable schema with demo accounts')
const { chromium } = await import(process.env.FITZONE_PLAYWRIGHT_MODULE ?? 'playwright')
const password = process.env.FITZONE_DEMO_PASSWORD ?? 'FitZoneDemo!2026'
const suffix = randomUUID().slice(0, 8)
const email = `ui-link-${suffix}@fitzone.example`
const name = `Hội viên trình duyệt ${suffix}`
const timezoneId = 'Asia/Ho_Chi_Minh'
const errors = []
const browser = await chromium.launch()
const button = (scope, name) => scope.getByRole('button', { name, exact: true })
const heading = (scope, name) => scope.getByRole('heading', { name, exact: true })

async function open(width) {
  const page = await browser.newPage({ viewport: { width, height: 900 }, locale: 'vi-VN', timezoneId })
  page.setDefaultTimeout(15_000)
  page.on('pageerror', (error) => errors.push(error.message))
  await page.goto(origin.href)
  return page
}

async function login(page, loginEmail, path) {
  await page.getByLabel('Email', { exact: true }).fill(loginEmail)
  await page.getByLabel('Mật khẩu', { exact: true }).fill(password)
  await button(page, 'Đăng nhập').click()
  await page.waitForURL((url) => url.pathname === path)
}

async function go(page, label) {
  const mobile = page.viewportSize().width < 981
  if (mobile) await button(page, 'Menu').click()
  const navigation = mobile ? page.getByRole('dialog', { name: 'Menu FITZONE' }) : page.getByRole('navigation', { name: 'Không gian làm việc' })
  await navigation.getByRole('link', { name: label, exact: true }).click()
  await page.getByRole('heading', { level: 1 }).first().waitFor()
}

try {
  const admin = await open(1440)
  await login(admin, 'admin@fitzone.example', '/quan-tri')
  await go(admin, 'Hội viên')
  await button(admin, 'Thêm hội viên').click()
  const createDialog = admin.getByRole('dialog')
  await createDialog.getByLabel('Họ và tên', { exact: true }).fill(name)
  await createDialog.getByLabel('Email liên hệ', { exact: true }).fill(email)
  const createdRequest = admin.waitForResponse((res) => res.request().method() === 'POST' && new URL(res.url()).pathname === '/api/v1/members')
  await button(createDialog, 'Lưu hồ sơ').click()
  const created = await createdRequest
  assert.equal(created.status(), 201)
  const original = (await created.json()).data
  await heading(admin, name).waitFor()
  await button(admin, 'Cấp mã liên kết').click()
  await button(admin, 'Đã xác minh, cấp mã').click()
  const issued = createDialog.getByLabel('Mã liên kết', { exact: true })
  await issued.waitFor()
  const code = await issued.inputValue()
  assert.match(code, /^[A-Za-z0-9_-]{43}$/)
  await button(createDialog, 'Đóng').click()

  const member = await open(390)
  await member.getByRole('link', { name: 'Đăng ký hội viên', exact: true }).click()
  await member.getByLabel('Họ và tên', { exact: true }).fill(name)
  await member.getByLabel('Email', { exact: true }).fill(email)
  await member.getByLabel('Số điện thoại', { exact: true }).fill('0918283962')
  await member.getByLabel('Mật khẩu', { exact: true }).fill(password)
  await button(member, 'Tạo tài khoản').click()
  await member.waitForURL('**/dang-nhap')
  await login(member, email, '/hoi-vien')
  await go(member, 'Hồ sơ của tôi')
  await button(member, 'Liên kết hồ sơ tại quầy').click()
  await member.getByRole('dialog').getByLabel('Mã liên kết', { exact: true }).fill(code)
  await button(member, 'Xác nhận liên kết').click()
  await member.waitForURL('**/dang-nhap')
  await member.getByText('Đã liên kết hồ sơ. Hãy đăng nhập lại.', { exact: true }).waitFor()
  await login(member, email, '/hoi-vien')
  await member.getByText(new RegExp(original.code)).waitFor()
  console.log('PASS browser verified desk issue → member redemption → session renewal → original member ID')

  await go(admin, 'Huấn luyện & phòng tập')
  const entry = admin.getByRole('article').filter({ hasText: 'PT-DEMO-001' })
  await entry.getByRole('link', { name: 'Phân công', exact: true }).click()
  await button(admin, 'Phân công hội viên').click()
  const assign = admin.getByRole('dialog')
  await assign.getByLabel('Tìm hội viên', { exact: true }).fill(name)
  await assign.getByRole('option', { name: new RegExp(original.code) }).waitFor({ state: 'attached' })
  await assign.getByLabel('Hội viên', { exact: true }).selectOption(original.id)
  await button(assign, 'Lưu phân công').click()
  await heading(admin, name).waitFor()
  const trainer = await open(1440)
  await login(trainer, 'trainer@fitzone.example', '/huan-luyen-vien')
  await go(trainer, 'Hội viên phụ trách')
  const assigned = trainer.getByRole('article').filter({ hasText: name })
  await button(assigned, 'Xem chỉ số InBody').click()
  const measurements = trainer.getByRole('dialog')
  await measurements.getByText('Chưa có lần đo.', { exact: true }).waitFor()
  assert.equal(await button(measurements, 'Ghi lần đo').count(), 0)
  console.log('PASS browser operator assigns and trainer views own member measurements')

  await go(member, 'Lớp tập')
  const query = member.waitForResponse((res) => {
    const url = new URL(res.url())
    return url.pathname === '/api/v1/classes' && url.searchParams.has('from') && url.searchParams.has('to')
  })
  await button(member, 'Lịch tuần').click()
  const weekResponse = await query
  assert.equal(weekResponse.status(), 200)
  const range = new URL(weekResponse.url()).searchParams
  const from = new Date(range.get('from'))
  const to = new Date(range.get('to'))
  const localDate = new Date(from.getTime() + 7 * 3_600_000)
  assert.equal(localDate.getUTCDay(), 1)
  assert.equal(localDate.getUTCHours(), 0)
  assert.equal(to - from, 7 * 86_400_000)
  const week = member.getByRole('heading', { name: /^Tuần / })
  const current = await week.textContent()
  await button(member, 'Tuần sau').click()
  assert.notEqual(await week.textContent(), current)
  await button(member, 'Tuần trước').click()
  assert.equal(await week.textContent(), current)
  assert.ok(await member.evaluate(() => document.documentElement.scrollWidth <= innerWidth))
  console.log('PASS weekly calendar calls real API on correct Vietnam Monday, navigates week and fits 390px')
  assert.deepEqual(errors, [])
} finally {
  await browser.close()
}
