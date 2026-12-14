export type MacroValues = { calories: number; proteinG: number; carbohydrateG: number; fatG: number }

export function cartTotal(lines: Iterable<{ priceVnd: string; quantity: number }>) {
  let total = 0n
  for (const { priceVnd, quantity } of lines) total += BigInt(priceVnd) * BigInt(quantity)
  return total.toString()
}

export function macroTotals(lines: Iterable<MacroValues & { quantity: number }>) {
  const totals: MacroValues = { calories: 0, proteinG: 0, carbohydrateG: 0, fatG: 0 }
  for (const line of lines) {
    totals.calories += line.calories * line.quantity
    totals.proteinG += line.proteinG * line.quantity
    totals.carbohydrateG += line.carbohydrateG * line.quantity
    totals.fatG += line.fatG * line.quantity
  }
  return { calories: Math.round(totals.calories), proteinG: Number(totals.proteinG.toFixed(2)), carbohydrateG: Number(totals.carbohydrateG.toFixed(2)), fatG: Number(totals.fatG.toFixed(2)) }
}

export function nextFoodStatus(status: string) {
  return ({ CONFIRMED: 'PREPARING', PREPARING: 'READY', READY: 'COMPLETED' } as const)[status as 'CONFIRMED' | 'PREPARING' | 'READY']
}
