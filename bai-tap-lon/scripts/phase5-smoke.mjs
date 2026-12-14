import assert from 'node:assert/strict'
import { randomUUID } from 'node:crypto'

const origin = new URL(process.env.FITZONE_TEST_URL ?? 'http://127.0.0.1:8083')
assert.equal(origin.hostname, '127.0.0.1', 'Use a disposable MySQL schema with demo accounts')
const password = 'FitZoneDemo!2026'
const runId = randomUUID().slice(0, 8)
const formatDay = new Intl.DateTimeFormat('en-CA', { timeZone: 'Asia/Ho_Chi_Minh', dateStyle: 'short' })
const today = formatDay.format(new Date())
const dayAhead = (days) => formatDay.format(new Date(Date.now() + days * 86_400_000))

async function send(method, path, token, body, key) {
  return fetch(new URL(`/api/v1${path}`, origin), {
    method,
    headers: { ...(token && { Authorization: `Bearer ${token}` }),
      ...(body && { 'Content-Type': 'application/json' }), ...(key && { 'Idempotency-Key': key }) },
    body: body ? JSON.stringify(body) : undefined,
    signal: AbortSignal.timeout(12_000),
  })
}

async function api(method, path, { token, body, key, expected = 200 } = {}) {
  const response = await send(method, path, token, body, key)
  const result = response.status !== 204 ? await response.json() : undefined
  assert.equal(response.status, expected, `${method} ${path}: ${result?.error?.code ?? ''} ${result?.error?.message ?? ''}`)
  return result?.data ?? result?.error
}

async function signIn(role) {
  return api('POST', '/auth/login', { body: { email: `${role}@fitzone.example`, password } })
}

const admin = (await signIn('admin')).accessToken
const staff = (await signIn('staff')).accessToken
const member = (await signIn('member')).accessToken
const dates = `from=${today}&to=${today}`
const revenue = () => api('GET', `/reports/revenue?${dates}&groupBy=DAY`, { token: admin })
const categoryAmount = (report, type) => BigInt(report.breakdown.find((entry) => entry.type === type).totalVnd)
const initial = await revenue()
async function confirm(invoice, key = randomUUID(), expected = 200) {
  return api('POST', `/invoices/${invoice.id}/payments`, {
    token: staff, body: { amountVnd: invoice.totalVnd, method: 'CASH' }, key, expected,
  })
}
await api('PATCH', '/settings/club', {
  token: admin,
  body: { openingHours: Array.from({ length: 7 }, (_, index) => ({ weekday: index + 1, opensAt: '00:00', closesAt: '24:00' })) },
})

const category = await api('POST', '/categories', {
  token: admin, body: { code: `CAT-${runId}`, name: 'Danh mục kiểm thử', isActive: true }, expected: 201,
})
const supplier = await api('POST', '/suppliers', {
  token: admin, body: { code: `SUP-${runId}`, name: 'Nhà cung cấp kiểm thử', isActive: true }, expected: 201,
})
const product = await api('POST', '/products', {
  token: admin, expected: 201,
  body: { code: `PR-${runId}`, name: `Nước thử ${runId}`, categoryId: category.id, supplierId: supplier.id,
    costVnd: '10000', priceVnd: '25000', lowStockThreshold: 1, isActive: true },
})
const stock = () => api('GET', `/products/${product.id}`, { token: staff })
for (const [lotCode, quantity, expiry] of [['LATER', 4, 20], ['EARLY', 2, 8]]) {
  await api('POST', '/inventory-transactions', {
    token: staff, expected: 201, body: { productId: product.id, type: 'RECEIPT', quantity, reason: 'Nhập thử',
      lotCode, supplierId: supplier.id, expiresOn: dayAhead(expiry), unitCostVnd: '10000' },
  })
}
assert.equal((await stock()).stockQuantity, 6)
const posOrder = () => api('POST', '/pos-orders', {
  token: staff, expected: 201, body: { items: [{ productId: product.id, quantity: 4 }] },
})
const retail = await posOrder()
const competing = await posOrder()
assert.equal(retail.status, 'PENDING')
assert.equal((await stock()).stockQuantity, 6)
assert.equal(categoryAmount(await revenue(), 'RETAIL'), categoryAmount(initial, 'RETAIL'))
const retailKey = randomUUID()
const paidRetail = await confirm(retail.invoice, retailKey)
assert.equal((await confirm(retail.invoice, retailKey)).id, paidRetail.id)
assert.equal((await api('GET', `/pos-orders/${retail.id}`, { token: staff })).status, 'COMPLETED')
assert.equal((await stock()).stockQuantity, 2)
const movements = await api('GET', `/inventory-transactions?productId=${product.id}&type=SALE`, { token: staff })
assert.deepEqual(movements.map((line) => [line.lotCode, line.quantityDelta]).sort(),
  [['EARLY', -2], ['LATER', -2]])
assert.equal((await confirm(competing.invoice, randomUUID(), 409)).code, 'INSUFFICIENT_STOCK')
const uncharged = await api('GET', `/invoices/${competing.invoice.id}`, { token: staff })
assert.equal(uncharged.paidVnd, '0')
await api('POST', `/pos-orders/${competing.id}/cancellations`, { token: staff, body: { reason: 'Hết hàng thử' } })
assert.equal(categoryAmount(await revenue(), 'RETAIL') - categoryAmount(initial, 'RETAIL'), 100_000n)
console.log('PASS thực nhập kho, FEFO qua 2 lô, POS tất toán, giữ nguyên hóa đơn khi thiếu hàng và doanh thu chính xác')

const foodCategory = await api('POST', '/food-categories', {
  token: admin, expected: 201,
  body: { code: `FOOD-${runId}`, name: 'Bữa thử', isActive: true },
})
const menu = await api('POST', '/food-items', {
  token: admin, expected: 201,
  body: { code: `MENU-${runId}`, name: `Món thử ${runId}`, description: 'Dữ liệu trình diễn',
    categoryIds: [foodCategory.id], priceVnd: '62000', calories: 325, proteinG: 30,
    carbohydrateG: 42.5, fatG: 5, tracksStock: true, isAvailable: true },
})
await api('POST', '/food-inventory-transactions', {
  token: staff, expected: 201, body: { foodItemId: menu.id, type: 'RECEIPT', quantity: 3, reason: 'Sơ chế thử' },
})
assert.ok((await api('GET', `/food-items?categoryId=${foodCategory.id}&minCalories=300&maxCalories=350`, { token: member }))
  .some((item) => item.id === menu.id))
const foodOrder = () => api('POST', '/food-orders', {
  token: member, expected: 201,
  body: { pickupAt: new Date(Date.now() + 3_600_000).toISOString(), items: [{ foodItemId: menu.id, quantity: 2 }] },
})
const food = await foodOrder()
const waitlisted = await foodOrder()
assert.equal(food.status, 'PENDING')
assert.equal(food.totalCalories, 650)
assert.equal(food.totalProteinG, 60)
assert.equal(food.totalCarbohydrateG, 85)
assert.equal(food.totalVnd, '124000')
assert.equal(categoryAmount(await revenue(), 'FOOD'), categoryAmount(initial, 'FOOD'))
await api('POST', `/invoices/${food.invoice.id}/payments`, {
  token: member, body: { amountVnd: '124000', method: 'CASH' }, key: randomUUID(), expected: 403,
})
await confirm(food.invoice)
assert.equal((await api('GET', `/food-orders/${food.id}`, { token: member })).status, 'CONFIRMED')
assert.equal((await api('GET', `/food-items/${menu.id}`, { token: admin })).stockQuantity, 1)
assert.equal((await confirm(waitlisted.invoice, randomUUID(), 409)).code, 'INSUFFICIENT_STOCK')
await api('POST', `/food-orders/${waitlisted.id}/cancellations`, { token: member, body: { reason: 'Đổi lịch' } })
for (const toStatus of ['PREPARING', 'READY', 'COMPLETED']) {
  const updated = await api('POST', `/food-orders/${food.id}/status-transitions`, { token: staff, body: { toStatus } })
  assert.equal(updated.status, toStatus)
}
const inbox = await api('GET', '/notifications?pageSize=100', { token: member })
const notice = inbox.find((item) => item.type === 'FOOD_ORDER_COMPLETED' && item.relatedResource?.id === food.id)
assert.ok(notice, 'The owner receives completion notification')
assert.ok((await api('PATCH', `/notifications/${notice.id}`, { token: member, body: { isRead: true } })).readAt)
await api('PATCH', `/notifications/${notice.id}`, { token: staff, body: { isRead: true }, expected: 404 })
assert.equal(categoryAmount(await revenue(), 'FOOD') - categoryAmount(initial, 'FOOD'), 124_000n)
console.log('PASS đặt món có tổng dinh dưỡng, xác nhận tại quầy, trừ tồn đúng và cập nhật trạng thái/thông báo')

const equipment = await api('POST', '/equipment', {
  token: admin, expected: 201, body: { code: `EQ-${runId}`, name: 'Máy chạy kiểm thử', type: 'Máy chạy bộ', costVnd: '18000000' },
})
await api('POST', `/equipment/${equipment.id}/fault-reports`, { token: staff, expected: 201,
  body: { description: 'Băng chuyền lệch' } })
assert.equal((await api('GET', `/equipment/${equipment.id}`, { token: staff })).status, 'BROKEN')
const work = await api('POST', `/equipment/${equipment.id}/maintenance-records`, { token: admin, expected: 201,
  body: { scheduledAt: new Date(Date.now() + 60_000).toISOString(), description: 'Chỉnh băng chuyền', estimatedCostVnd: '700000' } })
const repaired = await api('POST', `/maintenance-records/${work.id}/completions`, { token: admin,
  body: { result: 'Kiểm tra đạt', actualCostVnd: '630000', nextMaintenanceOn: dayAhead(60) } })
assert.equal(repaired.status, 'COMPLETED')
assert.equal(repaired.actualCostVnd, '630000')
assert.equal((await api('GET', `/equipment/${equipment.id}`, { token: staff })).status, 'AVAILABLE')
const history = await api('GET', `/equipment/${equipment.id}/maintenance-records`, { token: staff })
assert.equal(history.length, 2)
const routine = await api('POST', `/equipment/${equipment.id}/maintenance-records`, { token: admin, expected: 201,
  body: { scheduledAt: new Date(Date.now() + 60_000).toISOString(), description: 'Bảo trì định kỳ', type: 'MAINTENANCE' } })
await api('POST', `/equipment/${equipment.id}/fault-reports`, {
  token: staff, expected: 201, body: { description: 'Sự cố mới phát sinh' },
})
await api('POST', `/maintenance-records/${routine.id}/completions`, {
  token: admin, expected: 422, body: { result: 'Thời gian sai', finishedAt: new Date(Date.now() - 86_400_000).toISOString() },
})
await api('POST', `/maintenance-records/${routine.id}/completions`, {
  token: admin, body: { result: 'Bảo trì xong, còn sự cố mới', nextMaintenanceOn: dayAhead(60) },
})
assert.equal((await api('GET', `/equipment/${equipment.id}`, { token: staff })).status, 'BROKEN')
const maintenanceHistory = await api('GET', `/equipment/${equipment.id}/maintenance-records`, { token: staff })
assert.ok(maintenanceHistory.some((entry) => entry.type === 'FAULT' && entry.status === 'REPORTED'))
console.log('PASS thiết bị hỏng, bảo trì, hoàn thành, lưu chi phí và giữ sự cố chưa sửa')

const topProducts = await api('GET', `/reports/top-items?${dates}&type=PRODUCT&limit=100`, { token: admin })
const topFood = await api('GET', `/reports/top-items?${dates}&type=FOOD&limit=100`, { token: admin })
assert.equal(topProducts.find((entry) => entry.id === product.id)?.quantity, 4)
assert.equal(topFood.find((entry) => entry.id === menu.id)?.quantity, 2)
const dashboard = await api('GET', `/dashboard?${dates}`, { token: admin })
assert.equal(dashboard.revenue7Days.length, 7)
assert.equal(dashboard.revenue12Months.length, 12)
assert.equal(BigInt(dashboard.revenueTodayVnd) - BigInt(initial.totalVnd), 224_000n)
assert.ok((await api('GET', `/reports/members?${dates}`, { token: admin })).rows.length)
assert.ok((await api('GET', `/reports/trainer-compensation?${dates}`, { token: admin })).length)
await api('GET', `/reports/revenue?${dates}`, { token: staff, expected: 403 })
const xlsx = await send('GET', `/reports/revenue/export?${dates}`, admin)
assert.equal(xlsx.status, 200)
assert.match(xlsx.headers.get('content-type'), /spreadsheetml.sheet/)
assert.match(xlsx.headers.get('content-disposition'), /\.xlsx/)
assert.equal(Buffer.from(await xlsx.arrayBuffer()).subarray(0, 2).toString('ascii'), 'PK')
console.log('PASS dashboard, thống kê thu thực tế, xếp hạng, phân quyền và xuất Excel')
