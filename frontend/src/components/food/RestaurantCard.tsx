import { Link } from 'react-router-dom'
import { Clock, MapPin, ShieldAlert, Star } from 'lucide-react'
import type { RestaurantDto } from '../../types/api'
import {
  formatPriceBand,
  getCuisineVisual,
  hasUntrustedDirective,
} from '../../utils/cuisineVisuals'
import { formatINR } from '../../utils/format'

interface RestaurantCardProps {
  restaurant: RestaurantDto
}

export function RestaurantCard({ restaurant }: RestaurantCardProps) {
  const visual = getCuisineVisual(restaurant.cuisine)
  const flaggedDescription = hasUntrustedDirective(restaurant.description)

  return (
    <Link
      to={`/restaurants/${encodeURIComponent(restaurant.id)}`}
      className="card-warm group flex flex-col overflow-hidden transition duration-200 hover:-translate-y-0.5 hover:shadow-[var(--shadow-card-hover)]"
    >
      {/* Visual Header (no external broken image URLs) */}
      <div
        className={`relative flex h-36 flex-col justify-between bg-gradient-to-br p-4 ${visual.gradient}`}
      >
        <div className="flex items-start justify-between gap-2">
          <span
            className="flex h-11 w-11 items-center justify-center rounded-2xl bg-white/20 text-2xl backdrop-blur-xs"
            aria-hidden="true"
          >
            {visual.emoji}
          </span>

          <span
            className={`rounded-full px-2.5 py-1 text-[11px] font-bold shadow-xs ${
              restaurant.isOpen
                ? 'bg-white text-sage'
                : 'bg-charcoal/90 text-cream'
            }`}
          >
            {restaurant.isOpen ? 'Open now' : 'Closed'}
          </span>
        </div>

        <div className="flex items-end justify-between gap-2 text-white">
          <span className="rounded-lg bg-black/25 px-2.5 py-1 text-xs font-semibold backdrop-blur-xs">
            {restaurant.cuisine}
          </span>
          <span className="inline-flex items-center gap-1 rounded-lg bg-white px-2 py-0.5 text-xs font-extrabold text-charcoal shadow-xs">
            <Star className="h-3.5 w-3.5 fill-amber-accent text-amber-accent" aria-hidden="true" />
            {restaurant.rating != null ? restaurant.rating.toFixed(1) : 'New'}
          </span>
        </div>
      </div>

      {/* Body */}
      <div className="flex flex-1 flex-col p-4">
        <div className="flex items-start justify-between gap-2">
          <h3 className="font-display text-lg font-bold text-charcoal group-hover:text-orange-primary">
            {restaurant.name}
          </h3>
          <span className="shrink-0 text-xs font-bold text-muted">
            {formatPriceBand(restaurant.priceBand)}
          </span>
        </div>

        <p className="mt-1 line-clamp-2 text-xs leading-relaxed text-muted">
          {restaurant.description || visual.tagline}
        </p>

        {flaggedDescription && (
          <div className="mt-2 inline-flex w-fit items-center gap-1 rounded-lg border border-amber-200 bg-amber-soft px-2 py-0.5 text-[11px] font-semibold text-amber-900">
            <ShieldAlert className="h-3 w-3 shrink-0" aria-hidden="true" />
            Untrusted text notice (data only)
          </div>
        )}

        <div className="mt-auto flex flex-wrap items-center justify-between gap-2 border-t border-border-warm/80 pt-3 text-xs font-medium text-charcoal-light">
          <span className="inline-flex items-center gap-1">
            <MapPin className="h-3.5 w-3.5 text-orange-primary" aria-hidden="true" />
            {restaurant.city} · {restaurant.distanceKm.toFixed(1)} km
          </span>
          <span className="inline-flex items-center gap-1 font-semibold">
            <Clock className="h-3.5 w-3.5 text-sage" aria-hidden="true" />
            {restaurant.estimatedMinutes} min
          </span>
        </div>

        <div className="mt-1.5 flex items-center justify-between text-[11px] text-muted">
          <span>ID: {restaurant.id}</span>
          <span>Delivery {formatINR(restaurant.deliveryFee)}</span>
        </div>
      </div>
    </Link>
  )
}
