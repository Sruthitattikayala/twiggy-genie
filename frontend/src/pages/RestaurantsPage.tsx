import { useCallback, useEffect, useState } from 'react'
import { useSearchParams, Link } from 'react-router-dom'
import {
  AlertCircle,
  Filter,
  RotateCcw,
  Search,
  UtensilsCrossed,
} from 'lucide-react'
import { catalogApi } from '../api/catalogApi'
import { parseApiError } from '../api/client'
import { useProfile } from '../context/ProfileContext'
import type { RestaurantDto } from '../types/api'
import { RestaurantCard } from '../components/food/RestaurantCard'
import { LoadingSpinner } from '../components/common/LoadingSpinner'
import { EmptyState } from '../components/common/EmptyState'

export function RestaurantsPage() {
  const [searchParams, setSearchParams] = useSearchParams()
  const { profile } = useProfile()

  const [cities, setCities] = useState<string[]>([])
  const [cuisines, setCuisines] = useState<string[]>([])
  const [restaurants, setRestaurants] = useState<RestaurantDto[]>([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)

  const [query, setQuery] = useState(searchParams.get('query') ?? '')
  const [city, setCity] = useState(searchParams.get('city') ?? '')
  const [cuisine, setCuisine] = useState(searchParams.get('cuisine') ?? '')
  const [minRating, setMinRating] = useState(searchParams.get('minRating') ?? '')
  const [maxPriceBand, setMaxPriceBand] = useState(searchParams.get('maxPriceBand') ?? '')
  const [maxEta, setMaxEta] = useState(searchParams.get('maxEtaMinutes') ?? '')
  const [openOnly, setOpenOnly] = useState(searchParams.get('openOnly') === 'true')

  useEffect(() => {
    Promise.all([catalogApi.getCities(), catalogApi.getCuisines()])
      .then(([cityList, cuisineList]) => {
        setCities(cityList)
        setCuisines(cuisineList)
      })
      .catch(() => {
        // Non-fatal: search still works without dropdown lists
      })
  }, [])

  const fetchRestaurants = useCallback(async () => {
    setLoading(true)
    setError(null)
    try {
      const results = await catalogApi.searchRestaurants({
        query: query || undefined,
        city: city || undefined,
        cuisine: cuisine || undefined,
        minRating: minRating ? Number(minRating) : undefined,
        maxPriceBand: maxPriceBand ? Number(maxPriceBand) : undefined,
        openOnly: openOnly || undefined,
        maxEtaMinutes: maxEta ? Number(maxEta) : undefined,
        userCity: city || undefined,
      })
      setRestaurants(results)
    } catch (err) {
      setError(parseApiError(err).message)
    } finally {
      setLoading(false)
    }
  }, [query, city, cuisine, minRating, maxPriceBand, openOnly, maxEta, profile?.city])

  useEffect(() => {
    const timer = window.setTimeout(() => {
      void fetchRestaurants()
    }, 200)
    return () => window.clearTimeout(timer)
  }, [fetchRestaurants])

  useEffect(() => {
    const next = new URLSearchParams()
    if (query.trim()) next.set('query', query.trim())
    if (city) next.set('city', city)
    if (cuisine) next.set('cuisine', cuisine)
    if (minRating) next.set('minRating', minRating)
    if (maxPriceBand) next.set('maxPriceBand', maxPriceBand)
    if (maxEta) next.set('maxEtaMinutes', maxEta)
    if (openOnly) next.set('openOnly', 'true')
    setSearchParams(next, { replace: true })
  }, [query, city, cuisine, minRating, maxPriceBand, maxEta, openOnly, setSearchParams])

  const resetFilters = () => {
    setQuery('')
    setCity('')
    setCuisine('')
    setMinRating('')
    setMaxPriceBand('')
    setMaxEta('')
    setOpenOnly(false)
  }

  const hasFilters = Boolean(
    query || city || cuisine || minRating || maxPriceBand || maxEta || openOnly,
  )

  return (
    <div className="mx-auto max-w-7xl px-4 py-6 sm:px-6 sm:py-8">
      <div className="mb-6 flex flex-wrap items-end justify-between gap-4">
        <div>
          <h1 className="font-display text-3xl font-extrabold text-charcoal">
            Discover Restaurants
          </h1>
          <p className="mt-1 text-sm text-muted">
            Search all 120 official restaurants with live ratings, open status, and
            Haversine delivery ETA.
          </p>
        </div>

        <Link to="/foods" className="btn-secondary text-xs">
          <UtensilsCrossed className="h-4 w-4 text-orange-primary" aria-hidden="true" />
          Search Dishes Directly
        </Link>
      </div>

      {/* Filter Bar */}
      <section className="card-warm mb-6 p-4 sm:p-5" aria-label="Restaurant filters">
        <div className="mb-3 flex items-center justify-between gap-2">
          <span className="inline-flex items-center gap-1.5 text-sm font-bold text-charcoal">
            <Filter className="h-4 w-4 text-orange-primary" aria-hidden="true" />
            Search &amp; Filters
          </span>
          {hasFilters && (
            <button
              type="button"
              onClick={resetFilters}
              className="inline-flex items-center gap-1 text-xs font-semibold text-orange-primary hover:underline"
            >
              <RotateCcw className="h-3.5 w-3.5" aria-hidden="true" />
              Reset all
            </button>
          )}
        </div>

        <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-6">
          <div className="relative sm:col-span-2">
            <Search
              className="pointer-events-none absolute top-1/2 left-3 h-4 w-4 -translate-y-1/2 text-muted"
              aria-hidden="true"
            />
            <input
              type="search"
              placeholder="Name, cuisine, or city..."
              value={query}
              onChange={(e) => setQuery(e.target.value)}
              className="input-warm pl-9 text-sm"
            />
          </div>

          <select
            aria-label="Filter by city"
            value={city}
            onChange={(e) => setCity(e.target.value)}
            className="input-warm text-sm"
          >
            <option value="">All cities</option>
            {cities.map((c) => (
              <option key={c} value={c}>
                {c}
              </option>
            ))}
          </select>

          <select
            aria-label="Filter by cuisine"
            value={cuisine}
            onChange={(e) => setCuisine(e.target.value)}
            className="input-warm text-sm"
          >
            <option value="">All cuisines</option>
            {cuisines.map((c) => (
              <option key={c} value={c}>
                {c}
              </option>
            ))}
          </select>

          <select
            aria-label="Minimum rating"
            value={minRating}
            onChange={(e) => setMinRating(e.target.value)}
            className="input-warm text-sm"
          >
            <option value="">Any rating</option>
            <option value="3.5">3.5★ &amp; up</option>
            <option value="4.0">4.0★ &amp; up</option>
            <option value="4.5">4.5★ &amp; up</option>
          </select>

          <select
            aria-label="Maximum price band"
            value={maxPriceBand}
            onChange={(e) => setMaxPriceBand(e.target.value)}
            className="input-warm text-sm"
          >
            <option value="">Any price</option>
            <option value="1">₹ (Budget)</option>
            <option value="2">₹₹ (Moderate)</option>
            <option value="3">₹₹₹ (Premium)</option>
            <option value="4">₹₹₹₹ (Fine Dining)</option>
          </select>
        </div>

        <div className="mt-3 flex flex-wrap items-center gap-4 pt-2 text-sm">
          <label className="inline-flex cursor-pointer items-center gap-2 font-semibold text-charcoal">
            <input
              type="checkbox"
              checked={openOnly}
              onChange={(e) => setOpenOnly(e.target.checked)}
              className="h-4 w-4 rounded accent-orange-primary"
            />
            Open restaurants only
          </label>

          <label className="inline-flex items-center gap-2 font-medium text-charcoal-light">
            <span>Max ETA:</span>
            <select
              value={maxEta}
              onChange={(e) => setMaxEta(e.target.value)}
              className="rounded-lg border border-border-warm bg-surface px-2.5 py-1 text-xs font-semibold text-charcoal"
            >
              <option value="">Any time</option>
              <option value="30">≤ 30 min</option>
              <option value="45">≤ 45 min</option>
              <option value="60">≤ 60 min</option>
            </select>
          </label>

          <span className="ml-auto text-xs font-semibold text-muted">
            {loading ? 'Searching...' : `${restaurants.length} restaurant${restaurants.length === 1 ? '' : 's'}`}
          </span>
        </div>
      </section>

      {error && (
        <div
          role="alert"
          className="mb-6 flex items-center justify-between gap-3 rounded-2xl border border-red-200 bg-crimson-soft px-4 py-3 text-sm text-crimson"
        >
          <span className="flex items-center gap-2">
            <AlertCircle className="h-4 w-4 shrink-0" aria-hidden="true" />
            {error}
          </span>
          <button
            type="button"
            onClick={() => void fetchRestaurants()}
            className="font-bold underline"
          >
            Retry
          </button>
        </div>
      )}

      {loading ? (
        <LoadingSpinner label="Searching restaurants..." />
      ) : restaurants.length === 0 ? (
        <EmptyState
          title="No restaurants match your filters"
          description="Try widening your rating, price band, ETA, or clearing the search keyword."
          action={
            <button type="button" onClick={resetFilters} className="btn-primary text-sm">
              Clear Filters
            </button>
          }
        />
      ) : (
        <div className="grid gap-5 sm:grid-cols-2 lg:grid-cols-3">
          {restaurants.map((r) => (
            <RestaurantCard key={r.id} restaurant={r} />
          ))}
        </div>
      )}
    </div>
  )
}
