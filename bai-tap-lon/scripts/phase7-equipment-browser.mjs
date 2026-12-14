import assert from 'node:assert/strict'
import { mkdtemp, writeFile } from 'node:fs/promises'
import { tmpdir } from 'node:os'
import { join } from 'node:path'

const testUrl = new URL(process.env.FITZONE_UI_ORIGIN ?? 'http://127.0.0.1:5178')
assert.equal(testUrl.hostname, '127.0.0.1', 'Use a disposable MySQL schema with demo accounts')
assert.notEqual(testUrl.port, '5173', 'Use the disposable test Vite instance')
const origin = testUrl.origin
const { chromium } = await import(process.env.FITZONE_PLAYWRIGHT_MODULE ?? 'playwright')
const password = process.env.FITZONE_DEMO_PASSWORD ?? 'FitZoneDemo!2026'
const artifacts = process.env.FITZONE_QA_ARTIFACTS ?? await mkdtemp(join(tmpdir(), 'fitzone-phase7-browser-'))
const browser = await chromium.launch()
const messages = []
const page = await browser.newPage({ viewport: { width: 1440, height: 960 }, locale: 'vi-VN', acceptDownloads: true })
page.setDefaultTimeout(12_000)
page.on('pageerror', (error) => messages.push(error.message))
page.on('console', (event) => {
  if (event.type() === 'warning' || event.type() === 'error') messages.push(event.text())
})

function daysBefore(days) {
  const formatted = new Intl.DateTimeFormat('en-CA', {
    year: 'numeric', month: '2-digit', day: '2-digit', timeZone: 'Asia/Ho_Chi_Minh',
  }).format(new Date())
  return new Date(Date.parse(formatted) - days * 86_400_000).toISOString().slice(0, 10)
}

function apiResponse(method, pattern) {
  return page.waitForResponse((response) => response.request().method() === method
    && pattern.test(new URL(response.url()).pathname))
}

async function enter(label, path) {
  await page.getByRole('link', { name: label, exact: true }).click()
  await page.waitForURL(`**${path}`)
}

async function equipmentScenario() {
  await enter('Thiết bị', '/quan-tri/thiet-bi')
  await page.getByRole('table', { name: 'Danh sách thiết bị' }).waitFor()
  const suffix = Date.now().toString(36).toUpperCase()
  const code = 'EQ-P7-' + suffix
  const name = 'Máy kiểm thử ' + suffix
  const history = page.getByRole('heading', { name: 'Lịch sử sửa chữa và bảo trì', exact: true })
  const faultReason = 'Kiểm tra động cơ khi máy chạy'
  const repairReason = 'Thay dây curoa và chạy thử'
  const result = 'Động cơ chạy ổn định sau khi sửa'
  const nextDate = daysBefore(-7)

  await page.getByRole('button', { name: 'Thêm thiết bị', exact: true }).click()
  let dialog = page.getByRole('dialog', { name: 'Thêm thiết bị', exact: true })
  await dialog.getByLabel('Mã thiết bị').fill(code)
  await dialog.getByLabel('Tên thiết bị').fill(name)
  await dialog.getByLabel('Loại thiết bị').selectOption('TREADMILL')
  await dialog.getByLabel('Giá mua').fill('3200000')
  const createdResponse = apiResponse('POST', /\/api\/v1\/equipment$/)
  await dialog.getByRole('button', { name: 'Thêm thiết bị', exact: true }).click()
  const created = await createdResponse
  assert.equal(created.status(), 201)
  const { data: device } = await created.json()
  assert.equal(device.status, 'AVAILABLE')
  assert.equal(device.code, code)

  await page.getByRole('status').filter({ hasText: 'Đã thêm thiết bị.' }).waitFor()
  await page.getByLabel('Tìm thiết bị').fill(code)
  await page.getByRole('button', { name: 'Lọc thiết bị' }).click()
  await page.getByRole('link', { name: 'Xem hồ sơ ' + name }).click()
  await page.getByRole('heading', { level: 1, name, exact: true }).waitFor()

  await page.getByRole('button', { name: 'Sửa thiết bị', exact: true }).click()
  dialog = page.getByRole('dialog', { name: 'Sửa thiết bị', exact: true })
  await dialog.getByLabel('Giá mua').fill('3500000')
  await dialog.getByRole('button', { name: 'Lưu thay đổi', exact: true }).click()
  await page.getByText('3.500.000 ₫', { exact: true }).waitFor()

  await page.getByRole('button', { name: 'Báo hỏng', exact: true }).click()
  dialog = page.getByRole('dialog', { name: 'Báo thiết bị hỏng', exact: true })
  await dialog.getByLabel('Mô tả tình trạng hỏng').fill(faultReason)
  const faultResponse = apiResponse('POST', /\/equipment\/\d+\/fault-reports$/)
  await dialog.getByRole('button', { name: 'Gửi báo hỏng', exact: true }).click()
  const fault = await faultResponse
  assert.equal(fault.status(), 201)
  const { data: faultRecord } = await fault.json()
  assert.equal(faultRecord.status, 'REPORTED')
  await page.getByText('Đang hỏng', { exact: true }).waitFor()
  await page.getByText(faultReason, { exact: true }).waitFor()

  await page.getByRole('button', { name: 'Lên lịch bảo trì', exact: true }).click()
  dialog = page.getByRole('dialog', { name: 'Lên lịch bảo trì', exact: true })
  assert.equal(await dialog.getByLabel('Công việc', { exact: true }).inputValue(), 'REPAIR')
  await dialog.getByLabel('Nội dung công việc').fill(repairReason)
  await dialog.getByLabel('Chi phí dự kiến').fill('400000')
  const scheduleResponse = apiResponse('POST', /\/equipment\/\d+\/maintenance-records$/)
  await dialog.getByRole('button', { name: 'Lưu lịch bảo trì', exact: true }).click()
  const schedule = await scheduleResponse
  assert.equal(schedule.status(), 201)
  const { data: scheduled } = await schedule.json()
  assert.equal(scheduled.status, 'SCHEDULED')
  assert.equal(scheduled.type, 'REPAIR')
  await page.getByText('Đang bảo trì', { exact: true }).waitFor()
  assert.equal(await page.getByRole('button', { name: 'Ngừng sử dụng', exact: true }).count(), 0)

  const repair = page.getByRole('article').filter({ hasText: repairReason })
  await repair.getByRole('button', { name: 'Hoàn thành', exact: true }).click()
  dialog = page.getByRole('dialog', { name: 'Hoàn thành bảo trì', exact: true })
  await dialog.getByLabel('Kết quả thực hiện').fill(result)
  await dialog.getByLabel('Chi phí thực tế').fill('370000')
  await dialog.getByLabel('Ngày bảo trì tiếp theo').fill(nextDate)
  const completedResponse = apiResponse('POST', /\/maintenance-records\/\d+\/completions$/)
  await dialog.getByRole('button', { name: 'Xác nhận hoàn thành', exact: true }).click()
  const completed = await completedResponse
  assert.equal(completed.status(), 200)
  const { data: completion } = await completed.json()
  assert.equal(completion.status, 'COMPLETED')
  assert.equal(completion.actualCostVnd, '370000')
  assert.equal(completion.nextMaintenanceOn, nextDate)
  await page.getByText('Sẵn sàng', { exact: true }).waitFor()
  await repair.getByText('Chi phí thực tế 370.000 ₫', { exact: true }).waitFor()
  await page.getByText('Kết quả: ' + result, { exact: true }).waitFor()
  await history.waitFor()

  await page.screenshot({ path: join(artifacts, 'equipment-desktop.png'), fullPage: true })
  await page.setViewportSize({ width: 390, height: 844 })
  assert.ok(await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth))
  await page.screenshot({ path: join(artifacts, 'equipment-mobile.png'), fullPage: true })
  await page.getByRole('button', { name: 'Ngừng sử dụng', exact: true }).click()
  dialog = page.getByRole('dialog', { name: 'Ngừng sử dụng thiết bị', exact: true })
  await dialog.getByRole('button', { name: 'Xác nhận ngừng sử dụng', exact: true }).click()
  await page.getByText('Đã ngừng sử dụng thiết bị.', { exact: true }).waitFor()
  await page.getByLabel('Tìm thiết bị').fill(code)
  await page.getByLabel('Trạng thái', { exact: true }).selectOption('RETIRED')
  await page.getByRole('button', { name: 'Lọc thiết bị' }).click()
  await page.getByRole('link', { name: 'Xem hồ sơ ' + name }).click()
  await page.getByText('Kết quả: ' + result, { exact: true }).waitFor()
  await page.getByText(faultReason, { exact: true }).waitFor()
  console.log(`PASS thiết bị ${code} (#${device.id}), báo hỏng #${faultRecord.id}, sửa chữa #${scheduled.id}, chi phí 370000, giữ lịch sử sau ngừng sử dụng và không tràn ngang ở 390 px`)
}

async function reportScenario() {
  await page.setViewportSize({ width: 1440, height: 960 })
  await enter('Báo cáo', '/quan-tri/bao-cao')
  await page.getByRole('heading', { name: 'Chi tiết doanh thu', exact: true }).waitFor()
  const from = daysBefore(60)
  const to = daysBefore(1)
  await page.getByLabel('Từ ngày', { exact: true }).fill(from)
  await page.getByLabel('Đến ngày', { exact: true }).fill(to)
  await page.getByLabel('Nhóm theo', { exact: true }).selectOption('MONTH')
  const reportRequest = apiResponse('GET', /\/api\/v1\/reports\/revenue$/)
  await page.getByRole('button', { name: 'Áp dụng', exact: true }).click()
  const report = await reportRequest
  assert.equal(report.status(), 200)
  const { data: revenue } = await report.json()
  assert.equal(revenue.from, from)
  assert.equal(revenue.to, to)
  assert.equal(revenue.groupBy, 'MONTH')
  assert.ok(revenue.rows.length > 0)
  await page.getByRole('heading', { name: 'Chi tiết doanh thu', exact: true }).waitFor()
  const table = page.getByRole('table').filter({ has: page.getByRole('columnheader', { name: 'Tổng', exact: true }) })
  assert.equal(await table.locator('tbody tr').count(), revenue.rows.length)

  const exported = apiResponse('GET', /\/api\/v1\/reports\/revenue\/export$/)
  const download = page.waitForEvent('download')
  await page.getByRole('button', { name: 'Xuất Excel', exact: true }).click()
  const xlsx = await download
  const exportResponse = await exported
  assert.equal(exportResponse.status(), 200)
  assert.match(exportResponse.headers()['content-type'] ?? '', /^application\/vnd\.openxmlformats-office/)
  assert.equal(xlsx.suggestedFilename(), `fitzone-doanh-thu-${from}-${to}.xlsx`)
  await xlsx.saveAs(join(artifacts, 'revenue.xlsx'))
  await writeFile(join(artifacts, 'revenue-api.json'), JSON.stringify(revenue, null, 2))
  await page.screenshot({ path: join(artifacts, 'report-desktop.png'), fullPage: true })
  await page.setViewportSize({ width: 390, height: 844 })
  assert.ok(await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth))
  await page.screenshot({ path: join(artifacts, 'report-mobile.png'), fullPage: true })
  console.log(`PASS báo cáo ${from}–${to} theo tháng gồm ${revenue.rows.length} dòng, tổng ${revenue.totalVnd} VND, tải XLSX 200 và không tràn ngang ở 390 px`)
}

try {
  await page.goto(origin + '/dang-nhap')
  await page.getByLabel('Email', { exact: true }).fill('admin@fitzone.example')
  await page.getByLabel('Mật khẩu', { exact: true }).fill(password)
  await page.getByRole('button', { name: 'Đăng nhập', exact: true }).click()
  await page.waitForURL((url) => url.pathname.startsWith('/quan-tri'))
  await equipmentScenario()
  await reportScenario()
  assert.deepEqual(messages, [])
  console.log('PASS Chromium console và runtime sạch.')
} catch (error) {
  console.error('Thông báo giao diện:', await page.getByRole('alert').allTextContents())
  console.error('Console:', messages)
  throw error
} finally {
  await browser.close()
  console.log('Hiện vật:', artifacts)
}
