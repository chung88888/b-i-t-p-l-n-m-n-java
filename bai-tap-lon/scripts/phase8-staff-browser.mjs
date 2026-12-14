import assert from 'node:assert/strict'
import { randomUUID } from 'node:crypto'

// Run against a disposable seeded schema. This creates a staff account and tests an update and restoration of the reminder setting.
const base = new URL(process.env.FITZONE_BROWSER_URL ?? 'http://localhost:5179')
assert.ok(['127.0.0.1', 'localhost', '[::1]'].includes(base.hostname))
assert.notEqual(base.port, '5173')
const { chromium } = await import(process.env.FITZONE_PLAYWRIGHT_MODULE ?? 'playwright')
const browser = await chromium.launch({ headless: true })
const tag = randomUUID().slice(0, 8)
const password = process.env.FITZONE_DEMO_PASSWORD ?? 'FitZoneDemo!2026'
const account = { email: `staff-ui-${tag}@fitzone.example`, fullName: `Nhân sự UI ${tag}`, code: `UI-${tag}` }
const errors = []
const label = (view, text) => view.getByLabel(text, { exact: true })
const button = (view, text) => view.getByRole('button', { name: text, exact: true })
const heading = (view, text) => view.getByRole('heading', { name: text, exact: true })
const modal = (page) => page.getByRole('dialog')
const waitStatus = (page, text) => page.getByRole('status').filter({ hasText: text }).waitFor()

async function login(email, mobile = false) {
  const page = await browser.newPage({ viewport: mobile ? { width: 390, height: 844 } : { width: 1440, height: 900 } })
  page.setDefaultTimeout(14000)
  page.on('pageerror', (error) => errors.push(error.message))
  await page.goto(base.href)
  await label(page, 'Email').fill(email)
  await label(page, 'Mật khẩu').fill(password)
  await button(page, 'Đăng nhập').click()
  await page.waitForURL('**/quan-tri')
  return page
}

async function navigation(page) {
  if (page.viewportSize().width <= 980) {
    await button(page, 'Menu').click()
    return modal(page).getByRole('navigation')
  }
  return page.getByRole('navigation', { name: 'Không gian làm việc' })
}

async function go(page, name) {
  await (await navigation(page)).getByRole('link', { name, exact: true }).click()
}

async function search(page, field, query) {
  await label(page, field).fill(query)
  await button(page, 'Tìm kiếm').click()
}

try {
  const admin = await login('admin@fitzone.example')
  await go(admin, 'Nhân viên')
  await heading(admin, 'Nhân viên').waitFor()
  await button(admin, 'Tài khoản').click()
  await button(admin, 'Tạo tài khoản').click()
  await label(modal(admin), 'Họ và tên').fill(account.fullName)
  await label(modal(admin), 'Email đăng nhập').fill(account.email)
  await label(modal(admin), 'Mật khẩu khởi tạo').fill(password)
  await label(modal(admin), 'Nhân viên').check()
  await button(modal(admin), 'Tạo tài khoản').click()
  await waitStatus(admin, 'Đã tạo tài khoản.')
  await search(admin, 'Tìm tài khoản', account.email)

  const row = admin.getByRole('row').filter({ hasText: account.email })
  await button(row, 'Sửa tài khoản').click()
  const updatedName = account.fullName + ' cập nhật'
  await label(modal(admin), 'Họ và tên').fill(updatedName)
  await label(modal(admin), 'Huấn luyện viên').check()
  await button(modal(admin), 'Lưu tài khoản').click()
  await waitStatus(admin, 'Đã cập nhật tài khoản.')
  await row.getByText('Huấn luyện viên', { exact: true }).waitFor()
  console.log('PASS UI creates a workforce account, saves a new name and assigns a Trainer role')

  await button(row, 'Quyền tác vụ').click()
  await label(modal(admin), 'Ghi nhận check-in').check()
  await button(modal(admin), 'Lưu quyền tác vụ').click()
  await waitStatus(modal(admin), 'Đã lưu quyền tác vụ.')
  await button(modal(admin), 'Đóng').click()
  const activeEmployee = await login(account.email)
  await (await navigation(activeEmployee)).getByRole('link', { name: 'Check-in tại quầy', exact: true }).waitFor()
  console.log('PASS updated staff grant is reflected in the next login')

  await button(admin, 'Hồ sơ nhân viên').click()
  await button(admin, 'Thêm nhân viên').click()
  await label(modal(admin), 'Tìm tài khoản liên kết').fill(account.email)
  await label(modal(admin), 'Tài khoản liên kết').selectOption({ label: `${updatedName} · ${account.email}` })
  await label(modal(admin), 'Mã nhân viên').fill(account.code)
  await label(modal(admin), 'Điện thoại').fill('0917108172')
  await label(modal(admin), 'Chức danh').fill('Nhân viên quầy')
  await button(modal(admin), 'Lưu hồ sơ').click()
  await waitStatus(admin, 'Đã thêm hồ sơ nhân viên.')
  await search(admin, 'Tìm nhân viên', account.code)
  const employee = admin.getByRole('row').filter({ hasText: account.code.toUpperCase() })
  await button(employee, 'Sửa hồ sơ').click()
  await label(modal(admin), 'Chức danh').fill('Trợ lý huấn luyện viên')
  await label(modal(admin), 'Trạng thái hồ sơ').selectOption('INACTIVE')
  await button(modal(admin), 'Lưu hồ sơ').click()
  await waitStatus(admin, 'Đã cập nhật hồ sơ nhân viên.')
  await employee.getByText('Ngừng làm việc', { exact: true }).waitFor()
  await button(employee, 'Lưu trữ').click()
  await button(modal(admin), 'Xác nhận lưu trữ').click()
  await waitStatus(admin, 'Đã lưu trữ hồ sơ nhân viên.')
  await label(admin, 'Trạng thái hồ sơ').selectOption('ARCHIVED')
  await button(admin, 'Tìm kiếm').click()
  await employee.getByText('Đã lưu trữ', { exact: true }).waitFor()
  console.log('PASS employee linked to account, found, edited, archived and visible via archived filter')

  const manager = await login('manager@fitzone.example', true)
  const managerNavigation = await navigation(manager)
  assert.equal(await managerNavigation.getByRole('link', { name: 'Cài đặt', exact: true }).count(), 0)
  await managerNavigation.getByRole('link', { name: 'Nhân viên', exact: true }).click()
  await heading(manager, 'Nhân viên').waitFor()
  await button(manager, 'Tài khoản').click()
  await search(manager, 'Tìm tài khoản', account.email)
  const managed = manager.getByRole('row').filter({ hasText: account.email })
  await button(managed, 'Quyền tác vụ').click()
  assert.equal(await label(modal(manager), 'Ghi nhận check-in').isDisabled(), true)
  assert.equal(await button(modal(manager), 'Lưu quyền tác vụ').count(), 0)
  assert.equal(await manager.evaluate(() => document.documentElement.scrollWidth <= innerWidth), true)
  console.log('PASS Manager scope and read-only staff grants on 390px')

  await go(admin, 'Cài đặt')
  await heading(admin, 'Cài đặt phòng tập').waitFor()
  const reminders = label(admin, 'Nhắc trước khi gói hết hạn (ngày)')
  const oldDays = await reminders.inputValue()
  const monday = admin.getByRole('listitem').filter({ has: heading(admin, 'Thứ hai') })
  const existing = await monday.getByLabel(/^Giờ mở thứ hai /).count()
  if (!existing) await button(monday, 'Thêm khung thứ hai').click()
  await button(monday, 'Thêm khung thứ hai').click()
  await label(monday, `Giờ mở thứ hai ${Math.max(1, existing) + 1}`).fill(await label(monday, 'Giờ mở thứ hai 1').inputValue())
  await label(monday, `Giờ đóng thứ hai ${Math.max(1, existing) + 1}`).fill(await label(monday, 'Giờ đóng thứ hai 1').inputValue())
  await button(admin, 'Lưu cấu hình').click()
  await admin.getByRole('alert').filter({ hasText: 'không được giao nhau' }).waitFor()
  await button(admin, 'Hủy thay đổi').click()
  const newDays = String(oldDays === '7' ? 8 : 7)
  try {
    await reminders.fill(newDays)
    await button(admin, 'Lưu cấu hình').click()
    await waitStatus(admin, 'Đã lưu cấu hình phòng tập.')
    assert.equal(await reminders.inputValue(), newDays)
  } finally {
    await reminders.fill(oldDays)
    await button(admin, 'Lưu cấu hình').click()
    await waitStatus(admin, 'Đã lưu cấu hình phòng tập.')
    assert.equal(await reminders.inputValue(), oldDays)
  }
  console.log('PASS detects overlapping club hours, writes and restores reminders using the actual API')
  assert.deepEqual(errors, [], 'Browser page errors')
} catch (error) {
  for (const context of browser.contexts()) for (const page of context.pages()) {
    const alerts = await page.getByRole('alert').allTextContents().catch(() => [])
    if (alerts.length) console.error(new URL(page.url()).pathname, alerts)
  }
  throw error
} finally {
  await browser.close()
}
