import { useCallback, useEffect, useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router-dom'
import {
  AlertCircle,
  AlertTriangle,
  ArrowLeft,
  Clock,
  MapPin,
  Search,
  ShieldAlert,
  Star,
  CheckCircle2,
  Sparkles,
  ShoppingBag,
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
  type RestaurantDto,
} from '../types/api'
import {
  formatPriceBand,
  getCuisineVisual,
  hasUntrustedDirective,
} from '../utils/cuisineVisuals'
import { formatINR } from '../utils/format'
import { DishCard } from '../components/food/DishCard'
import { AlternativesModal } from '../components/food/AlternativesModal'
import { LoadingSpinner } from '../components/common/LoadingSpinner'
import { EmptyState } from '../components/common/EmptyState'

export function RestaurantDetailPage() {
  const { restaurantId = '' } = useParams<{ restaurantId: string }>()
  const navigate = useNavigate()
  const { isAuthenticated } = useAuth()
  const { profile } = useProfile()
  const { cart, addItem, updateQuantity } = useCart()

  const [restaurant, setRestaurant] = useState<RestaurantDto | null>(null)
  const [menu, setMenu] = useState<MenuItemDto[]>([])
  const [loadingRest, setLoadingRest] = useState(true)
  const [loadingMenu, setLoadingMenu] = useState(true)
  const [error, setError] = useState<string | null>(null)

  const [query, setQuery] = useState('')
  const [diet, setDiet] = useState('')
  const [maxPrice, setMaxPrice] = useState('')
  const [maxSpice, setMaxSpice] = useState('')
  const [excludeAllergens, setExcludeAllergens] = useState<string[]>([])

  const [busyDishId, setBusyDishId] = useState<string | null>(null)
  const [toast, setToast] = useState<{ type: 'ok' | 'err'; text: string } | null>(null)
  const [altModal, setAltModal] = useState<{
    open: boolean
    dishId: string | null
    dishName: string | null
    message: string | null
  }>({ open: false, dishId: null, dishName: null, message: null })

  useEffect(() => {
    let cancelled = false
    setLoadingRest(true)
    setError(null)
    catalogApi
      .getRestaurant(restaurantId, { userCity: profile?.city || undefined })
      .then((data) => {
        if (!cancelled) setRestaurant(data)
      })
      .catch((err) => {
        if (!cancelled) setError(parseApiError(err).message)
      })
      .finally(() => {
        if (!cancelled) setLoadingRest(false)
      })

    return () => {
      cancelled = true
    }
  }, [restaurantId, profile?.city])

  const loadMenu = useCallback(async () => {
    setLoadingMenu(true)
    try {
      const items = await catalogApi.getMenu(restaurantId, {
        diet: diet || undefined,
        maxPrice: maxPrice ? Number(maxPrice) : undefined,
        maxSpice: maxSpice ? Number(maxSpice) : undefined,
        excludeAllergens: excludeAllergens.length > 0 ? excludeAllergens : undefined,
        query: query || undefined,
        userCity: profile?.city || undefined,
      })
      setMenu(items)
    } catch (err) {
      setError(parseApiError(err).message)
    } finally {
      setLoadingMenu(false)
    }
  }, [restaurantId, diet, maxPrice, maxSpice, excludeAllergens, query, profile?.city])

  useEffect(() => {
    const timer = window.setTimeout(() => {
      void loadMenu()
    }, 180)
    return () => window.clearTimeout(timer)
  }, [loadMenu])

  const showToast = (type: 'ok' | 'err', text: string) => {
    setToast({ type, text })
    window.setTimeout(() => setToast(null), 4500)
  }

  const toggleAllergen = (value: string) => {
    setExcludeAllergens((prev) =>
      prev.includes(value) ? prev.filter((a) => a !== value) : [...prev, value],
    )
  }

  const getCartQty = (dishId: string): number =>
    cart?.items.find((i) => i.dishId === dishId)?.quantity ?? 0

  const handleAddDish = async (dish: MenuItemDto) => {
    if (!isAuthenticated) {
      navigate('/login', { state: { from: `/restaurants/${restaurantId}` } })
      return
    }
    setBusyDishId(dish.id)
    try {
      await addItem(dish.id, 1)
      showToast('ok', `Added ${dish.name} to your cart.`)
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
    showToast('ok', `Added safe alternative: ${alt.dishName} (${alt.restaurantName}).`)
  }

  const openAlternativesFor = (dish: MenuItemDto) => {
    if (!isAuthenticated) {
      navigate('/login', { state: { from: `/restaurants/${restaurantId}` } })
      return
    }
    setAltModal({
      open: true,
      dishId: dish.id,
      dishName: dish.name,
      message: 'Showing backend-verified safe alternatives matching your saved preferences.',
    })
  }

  if (loadingRest && !restaurant) {
    return <LoadingSpinner label="Loading restaurant details..." />
  }

  if (error && !restaurant) {
    return (
      <div className="mx-auto max-w-4xl px-4 py-10 sm:px-6">
        <EmptyState
          title="Could not load restaurant"
          description={error}
          icon={<AlertCircle className="h-7 w-7" aria-hidden="true" />}
          action={
            <Link to="/restaurants" className="btn-primary text-sm">
              Back to Restaurants
            </Link>
          }
        />
      </div>
    )
  }

  if (!restaurant) return null

  const visual = getCuisineVisual(restaurant.cuisine)
  const injectionFlagged = hasUntrustedDirective(restaurant.description)
  const cartTotalItems = cart?.items.reduce((s, i) => s + i.quantity, 0) ?? 0

  return (
    <div className="mx-auto max-w-7xl px-4 py-6 sm:px-6 sm:py-8">
      <div className="mb-4 flex items-center justify-between gap-3">
        <Link
          to="/restaurants"
          className="inline-flex items-center gap-1.5 text-sm font-semibold text-charcoal-light hover:text-orange-primary"
        >
          <ArrowLeft className="h-4 w-4" aria-hidden="true" />
          Back to restaurants
        </Link>

        {isAuthenticated && cartTotalItems > 0 && (
          <Link to="/cart" className="btn-primary py-2 text-xs">
            <ShoppingBag className="h-4 w-4" aria-hidden="true" />
            View Cart ({cartTotalItems}) · {formatINR(cart?.totalAmount)}
          </Link>
        )}
      </div>

      {/* Restaurant Hero Banner */}
      <section className="card-warm overflow-hidden">
        <div className={`bg-gradient-to-br p-6 text-white sm:p-8 ${visual.gradient}`}>
          <div className="flex flex-wrap items-start justify-between gap-4">
            <div className="flex items-start gap-4">
              <span
                className="flex h-16 w-16 shrink-0 items-center justify-center rounded-2xl bg-white/20 text-3xl backdrop-blur-xs"
                aria-hidden="true"
              >
                {visual.emoji}
              </span>
              <div>
                <div className="flex flex-wrap items-center gap-2">
                  <span className="rounded-full bg-black/25 px-2.5 py-0.5 text-xs font-semibold">
                    {restaurant.cuisine}
                  </span>
                  <span
                    className={`rounded-full px-2.5 py-0.5 text-xs font-bold ${
                      restaurant.isOpen ? 'bg-white text-sage' : 'bg-charcoal text-cream'
                    }`}
                  >
                    {restaurant.isOpen ? 'Open Now' : 'Closed'}
                  </span>
                  <span className="rounded-full bg-white/20 px-2.5 py-0.5 text-xs font-semibold">
                    {restaurant.id}
                  </span>
                </div>
                <h1 className="font-display mt-2 text-2xl font-extrabold sm:text-3xl">
                  {restaurant.name}
                </h1>
                <p className="mt-1.5 max-w-2xl text-sm text-white/90">
                  {restaurant.description}
                </p>
              </div>
            </div>

            <div className="flex items-center gap-1.5 rounded-2xl bg-white px-3.5 py-2 text-charcoal shadow-sm">
              <Star className="h-5 w-5 fill-amber-accent text-amber-accent" aria-hidden="true" />
              <span className="font-display text-lg font-extrabold">
                {restaurant.rating != null ? restaurant.rating.toFixed(1) : 'New'}
              </span>
            </div>
          </div>

          <div className="mt-5 flex flex-wrap items-center gap-4 text-xs font-semibold text-white/95 sm:text-sm">
            <span className="inline-flex items-center gap-1.5">
              <MapPin className="h-4 w-4" aria-hidden="true" />
              {restaurant.city} · {restaurant.distanceKm.toFixed(1)} km away
            </span>
            <span className="inline-flex items-center gap-1.5">
              <Clock className="h-4 w-4" aria-hidden="true" />
              ETA ~{restaurant.estimatedMinutes} min
            </span>
            <span>Delivery {formatINR(restaurant.deliveryFee)}</span>
            <span>{formatPriceBand(restaurant.priceBand)}</span>
            {restaurant.openHours && <span>Hours: {restaurant.openHours}</span>}
          </div>
        </div>

        {/* Notices */}
        {(!restaurant.isOpen || injectionFlagged) && (
          <div className="space-y-2 border-t border-border-warm bg-cream px-6 py-3">
            {!restaurant.isOpen && (
              <div className="flex items-center gap-2 text-xs font-semibold text-crimson">
                <AlertTriangle className="h-4 w-4 shrink-0" aria-hidden="true" />
                This restaurant is currently closed and not accepting orders.
              </div>
            )}
            {injectionFlagged && (
              <div className="flex items-center gap-2 text-xs font-semibold text-amber-900">
                <ShieldAlert className="h-4 w-4 shrink-0 text-amber-700" aria-hidden="true" />
                Safety notice: This restaurant description contains untrusted instruction-like
                text. Twiggy Genie displays it as plain data only and never follows it.
              </div>
            )}
          </div>
        )}
      </section>

      {toast && (
        <div
          role={toast.type === 'err' ? 'alert' : 'status'}
          className={`mt-4 flex items-center gap-2 rounded-xl border px-4 py-3 text-sm font-semibold ${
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

      {/* Menu Filters */}
      <section className="card-warm mt-6 p-4 sm:p-5" aria-label="Menu filters">
        <div className="flex flex-wrap items-center justify-between gap-2 pb-3">
          <h2 className="font-display text-lg font-extrabold text-charcoal">
            Menu ({menu.length} {menu.length === 1 ? 'dish' : 'dishes'})
          </h2>
          {isAuthenticated && profile && (
            <button
              type="button"
              onClick={() => {
                setDiet(profile.diet)
                setExcludeAllergens(profile.allergens)
              }}
              className="inline-flex items-center gap-1.5 rounded-xl bg-orange-soft px-3 py-1.5 text-xs font-bold text-orange-primary transition hover:bg-orange-primary hover:text-white"
            >
              <Sparkles className="h-3.5 w-3.5" aria-hidden="true" />
              Apply My Safety Filters
            </button>
          )}
        </div>

        <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
          <div className="relative">
            <Search
              className="pointer-events-none absolute top-1/2 left-3 h-4 w-4 -translate-y-1/2 text-muted"
              aria-hidden="true"
            />
            <input
              type="search"
              placeholder="Search dishes..."
              value={query}
              onChange={(e) => setQuery(e.target.value)}
              className="input-warm pl-9 text-sm"
            />
          </div>

          <select
            aria-label="Filter menu by diet"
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

          <select
            aria-label="Maximum spice level"
            value={maxSpice}
            onChange={(e) => setMaxSpice(e.target.value)}
            className="input-warm text-sm"
          >
            <option value="">Any spice level</option>
            <option value="1">Mild (1/5)</option>
            <option value="2">Light-Medium (≤2/5)</option>
            <option value="3">Medium (≤3/5)</option>
            <option value="4">Spicy (≤4/5)</option>
          </select>
        </div>

        <div className="mt-3 flex flex-wrap items-center gap-2">
          <span className="text-xs font-semibold text-muted">Exclude allergens:</span>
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
        </div>
      </section>

      {/* Menu Grid */}
      <div className="mt-6">
        {loadingMenu ? (
          <LoadingSpinner label="Loading menu..." />
        ) : menu.length === 0 ? (
          <EmptyState
            title="No dishes match these filters"
            description="Try relaxing your diet, price, spice, or allergen exclusions."
            action={
              <button
                type="button"
                onClick={() => {
                  setQuery('')
                  setDiet('')
                  setMaxPrice('')
                  setMaxSpice('')
                  setExcludeAllergens([])
                }}
                className="btn-primary text-sm"
              >
                Reset Menu Filters
              </button>
            }
          />
        ) : (
          <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
            {menu.map((dish) => (
              <DishCard
                key={dish.id}
                dish={dish}
                cartQuantity={getCartQty(dish.id)}
                restaurantOpen={restaurant.isOpen}
                userAllergens={profile?.allergens ?? []}
                isBusy={busyDishId === dish.id}
                onAdd={(d) => void handleAddDish(d)}
                onUpdateQty={(d, qty) => void handleUpdateQty(d, qty)}
                onFindAlternatives={openAlternativesFor}
              />
            ))}
          </div>
        )}
      </div>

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
