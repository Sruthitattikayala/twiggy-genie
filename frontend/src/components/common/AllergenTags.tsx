import { AlertTriangle, Info } from 'lucide-react'
import { formatAllergenLabel } from '../../utils/format'

interface AllergenTagsProps {
  allergens: string[]
  ingredientsVerified?: boolean
  userAllergens?: string[]
  compact?: boolean
}

export function AllergenTags({
  allergens,
  ingredientsVerified = true,
  userAllergens = [],
  compact = false,
}: AllergenTagsProps) {
  const userSet = new Set(userAllergens.map((a) => a.toLowerCase()))

  return (
    <div className="flex flex-wrap items-center gap-1.5">
      {allergens.map((allergen) => {
        const isConflict = userSet.has(allergen.toLowerCase())
        return (
          <span
            key={allergen}
            className={`inline-flex items-center gap-1 rounded-full border font-semibold ${
              compact ? 'px-2 py-0.5 text-[11px]' : 'px-2.5 py-0.5 text-xs'
            } ${
              isConflict
                ? 'border-crimson bg-crimson text-white'
                : 'border-amber-200 bg-amber-soft text-amber-900'
            }`}
          >
            {isConflict && <AlertTriangle className="h-3 w-3" aria-hidden="true" />}
            {formatAllergenLabel(allergen)}
          </span>
        )
      })}

      {allergens.length === 0 && (
        <span className="inline-flex items-center rounded-full border border-border-warm bg-cream px-2 py-0.5 text-[11px] font-medium text-muted">
          No listed allergens
        </span>
      )}

      {!ingredientsVerified && (
        <span
          className="inline-flex items-center gap-1 rounded-full border border-border-warm bg-cream-dark px-2 py-0.5 text-[11px] font-medium text-charcoal-light"
          title="Full ingredient list is not provided in the dataset; safety is verified against listed allergen tags only."
        >
          <Info className="h-3 w-3 text-muted" aria-hidden="true" />
          Unverified ingredients
        </span>
      )}
    </div>
  )
}
