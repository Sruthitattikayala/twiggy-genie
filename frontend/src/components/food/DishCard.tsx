import { Loader2, Minus, Plus, ShieldAlert, Star, Clock, Sparkles } from 'lucide-react'
import type { MenuItemDto } from '../../types/api'
import { formatINR } from '../../utils/format'
import { DietBadge } from '../common/DietBadge'
import { AllergenTags } from '../common/AllergenTags'
import { SpiceMeter } from '../common/SpiceMeter'

interface DishCardProps {
  dish: MenuItemDto
  cartQuantity?: number
  restaurantOpen?: boolean
  userAllergens?: string[]
  isBusy?: boolean
  showRestaurantName?: boolean
  onAdd: (dish: MenuItemDto) => void
  onUpdateQty?: (dish: MenuItemDto, nextQty: number) => void
  onFindAlternatives?: (dish: MenuItemDto) => void
}

export function DishCard({
  dish,
  cartQuantity = 0,
  restaurantOpen = true,
  userAllergens = [],
  isBusy = false,
  showRestaurantName = false,
  onAdd,
  onUpdateQty,
  onFindAlternatives,
}: DishCardProps) {
  const userSet = new Set(userAllergens.map((a) => a.toLowerCase()))
  const conflictingAllergens = dish.allergens.filter((a) =>
    userSet.has(a.toLowerCase()),
  )
  const canOrder = dish.isAvailable && restaurantOpen

  return (
    <article className="card-warm flex flex-col p-4 transition hover:border-orange-primary/35">
      <div className="flex items-start justify-between gap-2">
        <div className="flex flex-wrap items-center gap-1.5">
          <DietBadge diet={dish.jainFriendly ? 'jain' : dish.dietType} />
          {dish.jainFriendly && dish.dietType !== 'jain' && (
            <span className="rounded-full border border-green-200 bg-sage-soft px-2 py-0.5 text-[11px] font-semibold text-sage">
              Veg
            </span>
          )}
        </div>

        <span className="font-display text-lg font-extrabold text-charcoal">
          {formatINR(dish.price)}
        </span>
      </div>

      <h3 className="font-display mt-2.5 text-base font-bold text-charcoal">
        {dish.name}
      </h3>

      {showRestaurantName && (
        <p className="mt-0.5 text-xs font-medium text-orange-primary">
          {dish.restaurantName} ({dish.restaurantId})
        </p>
      )}

      <div className="mt-2 flex flex-wrap items-center gap-3 text-xs text-muted">
        {dish.rating != null && (
          <span className="inline-flex items-center gap-1 font-semibold text-charcoal-light">
            <Star className="h-3.5 w-3.5 fill-amber-accent text-amber-accent" aria-hidden="true" />
            {dish.rating.toFixed(1)}
          </span>
        )}
        <span className="inline-flex items-center gap-1">
          <Clock className="h-3.5 w-3.5" aria-hidden="true" />
          ~{dish.estimatedMinutes} min
        </span>
        <SpiceMeter level={dish.spiceLevel} />
      </div>

      <div className="mt-3">
        <AllergenTags
          allergens={dish.allergens}
          ingredientsVerified={dish.ingredientsVerified}
          userAllergens={userAllergens}
          compact
        />
      </div>

      {conflictingAllergens.length > 0 && (
        <div className="mt-2.5 flex items-center gap-1.5 rounded-xl border border-red-200 bg-crimson-soft px-2.5 py-1.5 text-xs font-semibold text-crimson">
          <ShieldAlert className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
          Matches your avoided allergen: {conflictingAllergens.join(', ')}
        </div>
      )}

      <div className="mt-auto flex items-center justify-between gap-2 pt-4">
        <span className="text-[11px] font-medium text-muted">{dish.id}</span>

        <div className="flex items-center gap-2">
          {onFindAlternatives && conflictingAllergens.length > 0 && (
            <button
              type="button"
              onClick={() => onFindAlternatives(dish)}
              className="btn-secondary px-2.5 py-1.5 text-xs"
            >
              <Sparkles className="h-3.5 w-3.5 text-orange-primary" aria-hidden="true" />
              Alternatives
            </button>
          )}

          {!canOrder ? (
            <span className="rounded-xl bg-cream-dark px-3 py-1.5 text-xs font-semibold text-muted">
              {!restaurantOpen ? 'Restaurant closed' : 'Unavailable'}
            </span>
          ) : cartQuantity > 0 && onUpdateQty ? (
            <div className="inline-flex items-center gap-1 rounded-xl border border-orange-primary/30 bg-orange-soft p-1">
              <button
                type="button"
                disabled={isBusy}
                onClick={() => onUpdateQty(dish, cartQuantity - 1)}
                className="flex h-7 w-7 items-center justify-center rounded-lg bg-white text-orange-primary shadow-xs hover:bg-cream disabled:opacity-50"
                aria-label={`Decrease quantity of ${dish.name}`}
              >
                <Minus className="h-3.5 w-3.5" aria-hidden="true" />
              </button>
              <span className="min-w-6 text-center text-sm font-bold text-charcoal">
                {isBusy ? (
                  <Loader2 className="mx-auto h-3.5 w-3.5 animate-spin" aria-hidden="true" />
                ) : (
                  cartQuantity
                )}
              </span>
              <button
                type="button"
                disabled={isBusy}
                onClick={() => onUpdateQty(dish, cartQuantity + 1)}
                className="flex h-7 w-7 items-center justify-center rounded-lg bg-orange-primary text-white shadow-xs hover:bg-orange-hover disabled:opacity-50"
                aria-label={`Increase quantity of ${dish.name}`}
              >
                <Plus className="h-3.5 w-3.5" aria-hidden="true" />
              </button>
            </div>
          ) : (
            <button
              type="button"
              disabled={isBusy}
              onClick={() => onAdd(dish)}
              className="btn-primary px-3.5 py-2 text-xs"
            >
              {isBusy ? (
                <>
                  <Loader2 className="h-3.5 w-3.5 animate-spin" aria-hidden="true" />
                  Adding...
                </>
              ) : (
                <>
                  <Plus className="h-3.5 w-3.5" aria-hidden="true" />
                  Add to Cart
                </>
              )}
            </button>
          )}
        </div>
      </div>
    </article>
  )
}
