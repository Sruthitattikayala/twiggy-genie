import { useState } from 'react'
import { Link } from 'react-router-dom'
import {
  ArrowRight,
  Clock,
  Loader2,
  Plus,
  ShieldCheck,
  Star,
} from 'lucide-react'
import type {
  AlternativeSuggestion,
  MenuItemDto,
  RestaurantDto,
} from '../../types/api'
import { formatINR } from '../../utils/format'
import { DietBadge } from '../common/DietBadge'
import { AllergenTags } from '../common/AllergenTags'

interface ChatDishCardsProps {
  alternatives?: AlternativeSuggestion[]
  dishes?: MenuItemDto[]
  restaurants?: RestaurantDto[]
  onAddToCart: (dishId: string, dishName: string) => Promise<void>
}

export function ChatDishCards({
  alternatives = [],
  dishes = [],
  restaurants = [],
  onAddToCart,
}: ChatDishCardsProps) {
  const [busyId, setBusyId] = useState<string | null>(null)

  if (alternatives.length === 0 && dishes.length === 0 && restaurants.length === 0) {
    return null
  }

  const handleAdd = async (dishId: string, name: string) => {
    setBusyId(dishId)
    try {
      await onAddToCart(dishId, name)
    } finally {
      setBusyId(null)
    }
  }

  return (
    <div className="ml-10 space-y-3">
      {/* Structured Safe Alternatives */}
      {alternatives.length > 0 && (
        <div>
          <p className="mb-1.5 flex items-center gap-1.5 text-[11px] font-bold uppercase tracking-wide text-sage">
            <ShieldCheck className="h-3.5 w-3.5" aria-hidden="true" />
            Safe Alternative Suggestions
          </p>
          <div className="grid gap-2.5 sm:grid-cols-2">
            {alternatives.map((alt) => (
              <div
                key={alt.dishId}
                className="flex flex-col rounded-2xl border border-green-200 bg-surface p-3.5 shadow-xs"
              >
                <div className="flex items-start justify-between gap-2">
                  <DietBadge diet={alt.jainFriendly ? 'jain' : alt.dietType} />
                  <span className="font-display text-sm font-extrabold text-charcoal">
                    {formatINR(alt.price)}
                  </span>
                </div>
                <p className="font-display mt-1.5 text-sm font-bold text-charcoal">
                  {alt.dishName}
                </p>
                <p className="text-[11px] font-medium text-orange-primary">
                  {alt.restaurantName} ({alt.restaurantId})
                </p>
                <p className="mt-1 text-[11px] text-sage">{alt.reason}</p>
                <div className="mt-2">
                  <AllergenTags
                    allergens={alt.allergens}
                    ingredientsVerified={alt.ingredientsVerified}
                    compact
                  />
                </div>
                <div className="mt-3 flex items-center justify-between gap-2">
                  <span className="inline-flex items-center gap-1 text-[11px] text-muted">
                    <Clock className="h-3 w-3" aria-hidden="true" />~{alt.estimatedMinutes} min
                  </span>
                  <button
                    type="button"
                    disabled={busyId === alt.dishId}
                    onClick={() => void handleAdd(alt.dishId, alt.dishName)}
                    className="btn-primary px-3 py-1.5 text-[11px]"
                  >
                    {busyId === alt.dishId ? (
                      <Loader2 className="h-3.5 w-3.5 animate-spin" aria-hidden="true" />
                    ) : (
                      <Plus className="h-3.5 w-3.5" aria-hidden="true" />
                    )}
                    Add to Cart
                  </button>
                </div>
              </div>
            ))}
          </div>
        </div>
      )}

      {/* Hydrated Dish Cards from Official IDs */}
      {dishes.length > 0 && (
        <div className="grid gap-2.5 sm:grid-cols-2">
          {dishes.map((dish) => (
            <div
              key={dish.id}
              className="flex flex-col rounded-2xl border border-border-warm bg-surface p-3.5 shadow-xs"
            >
              <div className="flex items-start justify-between gap-2">
                <DietBadge diet={dish.jainFriendly ? 'jain' : dish.dietType} />
                <span className="font-display text-sm font-extrabold text-charcoal">
                  {formatINR(dish.price)}
                </span>
              </div>
              <p className="font-display mt-1.5 text-sm font-bold text-charcoal">
                {dish.name}
              </p>
              <p className="text-[11px] font-medium text-orange-primary">
                {dish.restaurantName} · {dish.id}
              </p>
              <div className="mt-2">
                <AllergenTags
                  allergens={dish.allergens}
                  ingredientsVerified={dish.ingredientsVerified}
                  compact
                />
              </div>
              <div className="mt-3 flex items-center justify-between gap-2">
                <span className="inline-flex items-center gap-2 text-[11px] text-muted">
                  {dish.rating != null && (
                    <span className="inline-flex items-center gap-0.5 font-semibold text-charcoal-light">
                      <Star className="h-3 w-3 fill-amber-accent text-amber-accent" aria-hidden="true" />
                      {dish.rating.toFixed(1)}
                    </span>
                  )}
                  <span className="inline-flex items-center gap-0.5">
                    <Clock className="h-3 w-3" aria-hidden="true" />~{dish.estimatedMinutes} min
                  </span>
                </span>
                <button
                  type="button"
                  disabled={!dish.isAvailable || busyId === dish.id}
                  onClick={() => void handleAdd(dish.id, dish.name)}
                  className="btn-primary px-3 py-1.5 text-[11px]"
                >
                  {busyId === dish.id ? (
                    <Loader2 className="h-3.5 w-3.5 animate-spin" aria-hidden="true" />
                  ) : (
                    <Plus className="h-3.5 w-3.5" aria-hidden="true" />
                  )}
                  Add
                </button>
              </div>
            </div>
          ))}
        </div>
      )}

      {/* Hydrated Restaurant Cards */}
      {restaurants.length > 0 && (
        <div className="grid gap-2 sm:grid-cols-2">
          {restaurants.map((r) => (
            <Link
              key={r.id}
              to={`/restaurants/${encodeURIComponent(r.id)}`}
              className="flex items-center justify-between gap-3 rounded-2xl border border-border-warm bg-surface px-3.5 py-2.5 shadow-xs transition hover:border-orange-primary/40"
            >
              <div className="min-w-0">
                <p className="truncate text-sm font-bold text-charcoal">{r.name}</p>
                <p className="text-[11px] text-muted">
                  {r.cuisine} · {r.city} · ~{r.estimatedMinutes} min ·{' '}
                  <span className={r.isOpen ? 'text-sage font-semibold' : 'text-crimson font-semibold'}>
                    {r.isOpen ? 'Open' : 'Closed'}
                  </span>
                </p>
              </div>
              <ArrowRight className="h-4 w-4 shrink-0 text-orange-primary" aria-hidden="true" />
            </Link>
          ))}
        </div>
      )}
    </div>
  )
}
