import { useCallback, useEffect, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import {
  AlertCircle,
  CheckCircle2,
  Filter,
  Loader2,
  RotateCcw,
  Search,
  Sparkles,
} from 'lucide-react'
import { catalogApi } from '../api/catalogApi'
import { parseApiError } from '../api/client'
import { useAuth } from '../context/AuthContext'
import { useProfile } from '../context/ProfileContext'
import { useCart } from '../context/CartContext'
import {
  ALLERGEN_OPTIONS,
  DIET_OPTIONS,
  type AlternativeSuggestion,
  type MenuItemDto,
} from '../types/api'
import { DishCard } from '../components/food/DishCard'
import { AlternativesModal } from '../components/food/AlternativesModal'
import { LoadingSpinner } from '../components/common/LoadingSpinner'
import { EmptyState } from '../components/common/EmptyState'

const INITIAL_LIMIT = 48
const MAX_LIMIT = 120

/**
 * Global cross-restaurant dish search backed directly by GET /api/dishes/search
 * across all 3,000 official dishes in PostgreSQL.
 */
export function FoodSearchPage() {
  const navigate = useNavigate()
  const { isAuthenticated } = useAuth()
  const { profile } = useProfile()
  const { cart, addItem, updateQuantity } = useCart()

  const [cities, setCities] = useState<string[]>([])
  const [cuisines, setCuisines] = useState<string[]>([])

  const [query, setQuery] = useState('')
  const [city, setCity] = useState('')
  const [cuisine, setCuisine] = useState('')
  const [diet, setDiet] = useState('')
  const [maxPrice, setMaxPrice] = useState('')
  const [maxSpice, setMaxSpice] = useState('')
  const [excludeAllergens, setExcludeAllergens] = useState<string[]>([])

  const [limit, setLimit] = useState(INITIAL_LIMIT)
  const [dishes, setDishes] = useState<MenuItemDto[]>([])
  const [loading, setLoading] = useState(true)
  const [loadingMore, setLoadingMore] = useState(false)
  const [error, setError] = useState<string | null>(null)

  const [busyDishId, setBusyDishId] = useState<string | null>(null)
  const [toast, setToast] = useState<{ type: 'ok' | 'err'; text: string } | null>(null)
  const [altModal, setAltModal] = useState<{
    open: boolean
    dishId: string | null
    dishName: string | null
    message: string | null
  }>({ open: false, dishId: null, dishName: null, message: null })

  useEffect(() => {
    Promise.all([catalogApi.getCities(), catalogApi.getCuisines()])
      .then(([cList, cuList]) => {
        setCities(cList)
        setCuisines(cuList)
      })
      .catch(() => {})
  }, [])

  const runSearch = useCallback(
    async (requestedLimit: number, appendLoading = false) => {
      if (appendLoading) {
        setLoadingMore(true)
      } else {
        setLoading(true)
      }
      setError(null)
      try {
        const found = await catalogApi.searchDishes({
          query: query || undefined,
          city: city || undefined,
          cuisine: cuisine || undefined,
          diet: diet || undefined,
          maxPrice: maxPrice ? Number(maxPrice) : undefined,
          maxSpice: maxSpice ? Number(maxSpice) : undefined,
          excludeAllergens: excludeAllergens.length > 0 ? excludeAllergens : undefined,
          openOnly: true,
          limit: requestedLimit,
          userCity: city || undefined,
        })
        setDishes(found)
        setLimit(requestedLimit)
      } catch (err) {
        setError(parseApiError(err).message)
      } finally {
        setLoading(false)
        setLoadingMore(false)
      }
    },
    [query, city, cuisine, diet, maxPrice, maxSpice, excludeAllergens],
  )

  useEffect(() => {
    const timer = window.setTimeout(() => {
      void runSearch(INITIAL_LIMIT, false)
    }, 250)
    return () => window.clearTimeout(timer)
  }, [runSearch])

  const loadMore = async () => {
    const nextLimit = Math.min(MAX_LIMIT, limit + INITIAL_LIMIT)
    if (nextLimit <= limit) return
    await runSearch(nextLimit, true)
  }

  const showToast = (type: 'ok' | 'err', text: string) => {
    setToast({ type, text })
    window.setTimeout(() => setToast(null), 4500)
  }

  const toggleAllergen = (value: string) => {
    setExcludeAllergens((prev) =>
      prev.includes(value) ? prev.filter((a) => a !== value) : [...prev, value],
    )
  }

  const handleAddDish = async (dish: MenuItemDto) => {
    if (!isAuthenticated) {
      navigate('/login', { state: { from: '/foods' } })
      return
    }
    setBusyDishId(dish.id)
    try {
      await addItem(dish.id, 1)
      showToast('ok', `Added ${dish.name} from ${dish.restaurantName}.`)
    } catch (err) {
      const parsed = parseApiError(err)
      if (parsed.status === 409) {
        setAltModal({
          open: true,
          dishId: dish.id,
          dishName: dish.name,
          message: parsed.message,
        })
      } else {
        showToast('err', parsed.message)
      }
    } finally {
      setBusyDishId(null)
    }
  }

  const handleUpdateQty = async (dish: MenuItemDto, nextQty: number) => {
    setBusyDishId(dish.id)
    try {
      await updateQuantity(dish.id, nextQty)
    } catch (err) {
      showToast('err', parseApiError(err).message)
    } finally {
      setBusyDishId(null)
    }
  }

  const handleSelectAlternative = async (alt: AlternativeSuggestion) => {
    await addItem(alt.dishId, 1)
    showToast('ok', `Added safe alternative: ${alt.dishName}.`)
  }

  const resetFilters = () => {
    setQuery('')
    setCity('')
    setCuisine('')
    setDiet('')
    setMaxPrice('')
    setMaxSpice('')
    setExcludeAllergens([])
  }

  const getCartQty = (dishId: string): number =>
    cart?.items.find((i) => i.dishId === dishId)?.quantity ?? 0

  return (
    <div className="mx-auto max-w-7xl px-4 py-6 sm:px-6 sm:py-8">
      <div className="mb-6 flex flex-wrap items-end justify-between gap-4">
        <div>
          <h1 className="font-display text-3xl font-extrabold text-charcoal">
            Food Search &amp; Safety Filters
          </h1>
          <p className="mt-1 text-sm text-muted">
            Filter dishes across open restaurants by diet, allergens, price, and spice level.
          </p>
        </div>

        {isAuthenticated && profile && (
          <button
            type="button"
            onClick={() => {
              if (profile.city) setCity(profile.city)
              setDiet(profile.diet)
              setExcludeAllergens(profile.allergens)
              if (profile.defaultBudget != null) {
                setMaxPrice(String(profile.defaultBudget))
              }
            }}
            className="btn-primary py-2 text-xs"
          >
            <Sparkles className="h-4 w-4" aria-hidden="true" />
            Apply My Profile Safety Filters
          </button>
        )}
      </div>

      {/* Filters */}
      <section className="card-warm mb-6 p-4 sm:p-5" aria-label="Food filters">
        <div className="mb-3 flex items-center justify-between gap-2">
          <span className="inline-flex items-center gap-1.5 text-sm font-bold text-charcoal">
            <Filter className="h-4 w-4 text-orange-primary" aria-hidden="true" />
            Dish Filters
          </span>
          <button
            type="button"
            onClick={resetFilters}
            className="inline-flex items-center gap-1 text-xs font-semibold text-orange-primary hover:underline"
          >
            <RotateCcw className="h-3.5 w-3.5" aria-hidden="true" />
            Reset
          </button>
        </div>

        <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-6">
          <div className="relative sm:col-span-2">
            <Search
              className="pointer-events-none absolute top-1/2 left-3 h-4 w-4 -translate-y-1/2 text-muted"
              aria-hidden="true"
            />
            <input
              type="search"
              placeholder="e.g. Dosa, Biryani, Paneer, Gulab..."
              value={query}
              onChange={(e) => setQuery(e.target.value)}
              className="input-warm pl-9 text-sm"
            />
          </div>

          <select
            aria-label="City"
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
            aria-label="Cuisine"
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
            aria-label="Diet"
            value={diet}
            onChange={(e) => setDiet(e.target.value)}
            className="input-warm text-sm"
          >
            <option value="">All diets</option>
            {DIET_OPTIONS.map((d) => (
              <option key={d.value} value={d.value}>
                {d.label}
              </option>
            ))}
          </select>

          <input
            type="number"
            min="1"
            placeholder="Max price (₹)"
            value={maxPrice}
            onChange={(e) => setMaxPrice(e.target.value)}
            className="input-warm text-sm"
          />
        </div>

        <div className="mt-3 flex flex-wrap items-center gap-2">
          <select
            aria-label="Max spice level"
            value={maxSpice}
            onChange={(e) => setMaxSpice(e.target.value)}
            className="rounded-lg border border-border-warm bg-surface px-2.5 py-1 text-xs font-semibold text-charcoal"
          >
            <option value="">Any spice</option>
            <option value="1">Mild (1/5)</option>
            <option value="2">Light-Medium (≤2/5)</option>
            <option value="3">Medium (≤3/5)</option>
            <option value="4">Spicy (≤4/5)</option>
          </select>

          <span className="ml-1 text-xs font-semibold text-muted">Avoid:</span>
          {ALLERGEN_OPTIONS.map((a) => {
            const active = excludeAllergens.includes(a.value)
            return (
              <button
                key={a.value}
                type="button"
                onClick={() => toggleAllergen(a.value)}
                className={`rounded-full border px-2.5 py-1 text-xs font-semibold transition ${
                  active
                    ? 'border-crimson bg-crimson text-white'
                    : 'border-border-warm bg-surface text-charcoal hover:border-crimson/40'
                }`}
              >
                {active ? `No ${a.label}` : a.label}
              </button>
            )
          })}

          <span className="ml-auto text-xs font-semibold text-muted">
            {loading ? 'Searching all dishes...' : `${dishes.length} dish${dishes.length === 1 ? '' : 'es'} matched`}
          </span>
        </div>
      </section>

      {toast && (
        <div
          role={toast.type === 'err' ? 'alert' : 'status'}
          className={`mb-5 flex items-center gap-2 rounded-xl border px-4 py-3 text-sm font-semibold ${
            toast.type === 'ok'
              ? 'border-green-200 bg-sage-soft text-sage'
              : 'border-red-200 bg-crimson-soft text-crimson'
          }`}
        >
          {toast.type === 'ok' ? (
            <CheckCircle2 className="h-4 w-4 shrink-0" aria-hidden="true" />
          ) : (
            <AlertCircle className="h-4 w-4 shrink-0" aria-hidden="true" />
          )}
          <span>{toast.text}</span>
        </div>
      )}

      {error && (
        <div
          role="alert"
          className="mb-5 rounded-xl border border-red-200 bg-crimson-soft px-4 py-3 text-sm text-crimson"
        >
          {error}
        </div>
      )}

      {loading ? (
        <LoadingSpinner label="Searching all 3,000 official dishes..." />
      ) : dishes.length === 0 ? (
        <EmptyState
          title="No matching dishes found"
          description="Try relaxing your keyword, diet, price, spice, or allergen exclusions."
          action={
            <button type="button" onClick={resetFilters} className="btn-primary text-sm">
              Reset Filters
            </button>
          }
        />
      ) : (
        <>
          <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
            {dishes.map((dish) => (
              <DishCard
                key={dish.id}
                dish={dish}
                cartQuantity={getCartQty(dish.id)}
                restaurantOpen
                userAllergens={profile?.allergens ?? []}
                isBusy={busyDishId === dish.id}
                showRestaurantName
                onAdd={(d) => void handleAddDish(d)}
                onUpdateQty={(d, qty) => void handleUpdateQty(d, qty)}
                onFindAlternatives={(d) => {
                  if (!isAuthenticated) {
                    navigate('/login', { state: { from: '/foods' } })
                    return
                  }
                  setAltModal({
                    open: true,
                    dishId: d.id,
                    dishName: d.name,
                    message: 'Safe alternatives matching your saved profile preferences.',
                  })
                }}
              />
            ))}
          </div>

          {dishes.length >= limit && limit < MAX_LIMIT && (
            <div className="mt-8 flex justify-center">
              <button
                type="button"
                onClick={() => void loadMore()}
                disabled={loadingMore}
                className="btn-secondary px-6 py-2.5 text-sm"
              >
                {loadingMore ? (
                  <>
                    <Loader2 className="h-4 w-4 animate-spin" aria-hidden="true" />
                    Loading more dishes...
                  </>
                ) : (
                  'Load more matching dishes'
                )}
              </button>
            </div>
          )}
        </>
      )}

      <AlternativesModal
        open={altModal.open}
        dishId={altModal.dishId}
        dishName={altModal.dishName}
        conflictMessage={altModal.message}
        onClose={() =>
          setAltModal({ open: false, dishId: null, dishName: null, message: null })
        }
        onSelectAlternative={handleSelectAlternative}
      />
    </div>
  )
}
