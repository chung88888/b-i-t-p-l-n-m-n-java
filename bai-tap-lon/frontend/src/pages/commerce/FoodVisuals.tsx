import { Utensils } from 'lucide-react'
import { useState } from 'react'
import type { MacroValues } from '../../services/commerceMath'
import type { FoodItem } from '../../services/commerceTypes'

const menuPhotos: Record<string, number> = {
  'FOOD-CHICKEN': 0, 'FOOD-RICE': 1, 'FOOD-SALAD': 2, 'FOOD-EGGS': 3,
  'FOOD-SALMON': 4, 'FOOD-POTATO': 5, 'FOOD-YOGURT': 6, 'FOOD-SMOOTHIE': 7, 'FOOD-OATS': 8,
}

export function FoodPhoto({ item, eager = false }: { item: FoodItem; eager?: boolean }) {
  const [failedUrl, setFailedUrl] = useState<string>()
  const tile = menuPhotos[item.code]
  if (item.imageUrl && failedUrl !== item.imageUrl) return <img className="menu-photo" src={item.imageUrl} alt="" loading={eager ? 'eager' : 'lazy'} onError={() => setFailedUrl(item.imageUrl)} />
  if (tile === undefined) return <div className="menu-photo-fallback" aria-hidden="true"><Utensils size={34} /></div>
  return <div className="menu-photo menu-photo-tile" aria-hidden="true">
    <span style={{ backgroundPosition: `${tile % 3 * 50}% ${Math.floor(tile / 3) * 50}%` }} />
  </div>
}

export function FoodMacros({ values, detailed = false }: { values: MacroValues; detailed?: boolean }) {
  return <dl className="macro-strip">
    <div><dt>Năng lượng</dt><dd>{values.calories} kcal</dd></div>
    <div><dt>Protein</dt><dd>{values.proteinG} g</dd></div>
    {detailed && <><div><dt>Carbohydrate</dt><dd>{values.carbohydrateG} g</dd></div><div><dt>Chất béo</dt><dd>{values.fatG} g</dd></div></>}
  </dl>
}

