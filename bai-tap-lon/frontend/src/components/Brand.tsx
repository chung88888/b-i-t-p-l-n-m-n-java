import { Dumbbell } from 'lucide-react'

export function Brand() {
  return (
    <div className="brand" role="img" aria-label="Fitzone Gym & Yoga">
      <span className="brand-mark" aria-hidden="true"><Dumbbell size={24} strokeWidth={2.5} /></span>
      <span className="brand-type" aria-hidden="true">
        FIT<span>ZONE</span>
        <small>GYM &amp; YOGA</small>
      </span>
    </div>
  )
}
