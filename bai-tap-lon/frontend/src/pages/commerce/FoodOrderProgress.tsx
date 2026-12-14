const stages = [
  { state: 'PENDING', label: 'Thanh toán tại quầy' },
  { state: 'CONFIRMED', label: 'Đã thanh toán' },
  { state: 'PREPARING', label: 'Bếp chuẩn bị' },
  { state: 'READY', label: 'Có thể đến nhận' },
  { state: 'COMPLETED', label: 'Đã nhận món' },
]

export function FoodOrderProgress({ status }: { status: string }) {
  const current = stages.findIndex((stage) => stage.state === status)
  if (current < 0) return null
  return <ol className="food-order-progress" aria-label="Tiến độ đơn đồ ăn">
    {stages.map(({ state, label }, index) => <li key={state} data-reached={index <= current} aria-current={index === current ? 'step' : undefined}>{label}</li>)}
  </ol>
}
