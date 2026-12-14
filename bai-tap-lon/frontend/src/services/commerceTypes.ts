import type { MacroValues } from './commerceMath'
import type { Invoice } from './coreTypes'

export type Category = { id: string; code: string; name: string; isActive: boolean }
export type Supplier = Category & { phone?: string; email?: string; address?: string }
export type Product = Category & {
  categoryId: string; categoryName: string; supplierId?: string; supplierName?: string; costVnd: string; priceVnd: string
  stockQuantity: number; nearestExpiryOn?: string; lowStockThreshold: number; lowStock: boolean
}
export type StockEntry = {
  id: string; productId: string; productName: string; lotId: string; lotCode: string; type: string
  quantityDelta: number; unitCostVnd: string; reason?: string; createdAt: string; expiresOn?: string
}
export type FoodItem = MacroValues & {
  id: string; code: string; name: string; description?: string; imageUrl?: string; categoryIds: string[]; priceVnd: string
  tracksStock: boolean; isAvailable: boolean; stockQuantity: number | null
}
export type FoodStockEntry = { id: string; foodItemId: string; foodItemName: string; type: string; quantityDelta: number; reason?: string; createdAt: string }

export type OrderLine = {
  id: string; productId?: string; productName?: string; foodItemId?: string; foodName?: string
  unitPriceVnd: string; quantity: number; lineTotalVnd?: string
}

export type Order = {
  id: string; code: string; orderNo?: string; memberId?: string; memberName?: string; status: string; createdAt: string
  totalVnd: string; items: OrderLine[]; invoice: Invoice; pickupAt?: string; statusChangedAt?: string
  totalCalories?: number; totalProteinG?: number; totalCarbohydrateG?: number; totalFatG?: number
}
