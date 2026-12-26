import { Leaf, Egg, Drumstick, Sparkles } from 'lucide-react'
import { formatDietLabel, getDietBadgeClasses } from '../../utils/format'

interface DietBadgeProps {
  diet: string
  size?: 'sm' | 'md'
}

export function DietBadge({ diet, size = 'sm' }: DietBadgeProps) {
  const lower = diet.toLowerCase()
  const iconClass = size === 'sm' ? 'h-3.5 w-3.5' : 'h-4 w-4'
  const paddingClass =
    size === 'sm' ? 'px-2.5 py-0.5 text-xs' : 'px-3 py-1 text-sm'

  const Icon =
    lower === 'jain'
      ? Sparkles
      : lower === 'veg'
        ? Leaf
        : lower === 'eggetarian' || lower === 'egg'
          ? Egg
          : Drumstick

  return (
    <span
      className={`inline-flex items-center gap-1.5 rounded-full border font-semibold ${paddingClass} ${getDietBadgeClasses(diet)}`}
    >
      <Icon className={iconClass} aria-hidden="true" />
      {formatDietLabel(diet)}
    </span>
  )
}
