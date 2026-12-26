import { Flame } from 'lucide-react'

interface SpiceMeterProps {
  level: number | null | undefined
}

export function SpiceMeter({ level }: SpiceMeterProps) {
  if (level == null || level < 1) return null
  const clamped = Math.max(1, Math.min(5, level))

  return (
    <span
      className="inline-flex items-center gap-0.5"
      title={`Spice level ${clamped} out of 5`}
      aria-label={`Spice level ${clamped} out of 5`}
    >
      {Array.from({ length: 5 }).map((_, idx) => (
        <Flame
          key={idx}
          className={`h-3.5 w-3.5 ${
            idx < clamped ? 'fill-orange-primary text-orange-primary' : 'text-border-warm'
          }`}
          aria-hidden="true"
        />
      ))}
    </span>
  )
}
