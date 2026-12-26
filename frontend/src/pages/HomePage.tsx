import { useEffect, useState, type FormEvent } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import {
  ArrowRight,
  Check,
  Crown,
  LayoutGrid,
  Search,
  AlertCircle,
  MapPin,
  Clock,
  Star,
  Sparkles,
} from 'lucide-react'
import { catalogApi } from '../api/catalogApi'
import { orderApi } from '../api/orderApi'
import { parseApiError } from '../api/client'
import { useAuth } from '../context/AuthContext'
import { useProfile } from '../context/ProfileContext'
import { useCart } from '../context/CartContext'
import type { OrderView, RestaurantDto } from '../types/api'
import { formatINR } from '../utils/format'
import { getCuisineVisual } from '../utils/cuisineVisuals'
import { BurgerGenieMascot } from '../components/illustrations/BurgerGenieMascot'
import { FloatingFoodBubbles } from '../components/illustrations/FloatingFoodBubbles'
import { PiggyBankIllustration } from '../components/illustrations/PiggyBankIllustration'
import { DeliveryScooterIllustration } from '../components/illustrations/DeliveryScooterIllustration'
import { formatStatusLabel } from '../components/order/OrderTimeline'
import { LoadingSpinner } from '../components/common/LoadingSpinner'

const CUISINE_CHIPS = [
  { label: 'All Cuisines', emoji: '', to: '/restaurants', active: true },
  { label: 'Biryani', emoji: '🍲', to: '/restaurants?cuisine=Biryani', active: false },
  { label: 'South Indian', emoji: '🥞', to: '/restaurants?cuisine=South%20Indian', active: false },
  { label: 'North Indian', emoji: '🍛', to: '/restaurants?cuisine=North%20Indian', active: false },
  { label: 'Chinese', emoji: '🥢', to: '/restaurants?cuisine=Chinese', active: false },
  { label: 'Street Food', emoji: '🌮', to: '/restaurants?cuisine=Street%20Food', active: false },
  { label: 'Healthy', emoji: '🥗', to: '/restaurants?cuisine=Healthy', active: false },
  { label: 'Seafood', emoji: '🦐', to: '/restaurants?cuisine=Seafood', active: false },
  { label: 'Desserts', emoji: '🍨', to: '/restaurants?cuisine=Desserts', active: false },
]

const JOURNEY_STEPS = [
  { key: 'PLACED', label: 'Placed' },
  { key: 'ACCEPTED', label: 'Accepted' },
  { key: 'PREPARING', label: 'Preparing' },
  { key: 'OUT_FOR_DELIVERY', label: 'On the Way' },
  { key: 'DELIVERED', label: 'Delivered' },
] as const

export function HomePage() {
  const { isAuthenticated } = useAuth()
  const { profile } = useProfile()
  const { cart } = useCart()
  const navigate = useNavigate()

  const [searchText, setSearchText] = useState('')
  const [topRestaurants, setTopRestaurants] = useState<RestaurantDto[]>([])
  const [latestOrder, setLatestOrder] = useState<OrderView | null>(null)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)

  const activeCity = profile?.city ?? ''

  useEffect(() => {
    let cancelled = false
    setLoading(true)
    setError(null)

    catalogApi
      .searchRestaurants({
        city: activeCity || undefined,
        openOnly: true,
        minRating: 4.0,
        userCity: activeCity || undefined,
      })
      .then((restaurants) => {
        if (!cancelled) setTopRestaurants(restaurants.slice(0, 4))
      })
      .catch((err) => {
        if (!cancelled) setError(parseApiError(err).message)
      })
      .finally(() => {
        if (!cancelled) setLoading(false)
      })

    return () => {
      cancelled = true
    }
  }, [activeCity])

  useEffect(() => {
    if (!isAuthenticated) {
      setLatestOrder(null)
      return
    }
    let cancelled = false
    orderApi
      .listOrders()
      .then((orders) => {
        if (!cancelled) setLatestOrder(orders.length > 0 ? orders[0] : null)
      })
      .catch(() => {
        if (!cancelled) setLatestOrder(null)
      })
    return () => {
      cancelled = true
    }
  }, [isAuthenticated])

  const handleSearch = (e: FormEvent) => {
    e.preventDefault()
    const q = searchText.trim()
    navigate(q ? `/restaurants?query=${encodeURIComponent(q)}` : '/restaurants')
  }

  // Real budget values (never hardcoded fake amounts)
  const cartTotal = cart?.totalAmount ?? 0
  const savedBudget = profile?.defaultBudget ?? cart?.userBudget ?? null
  const highValueThreshold = 2000
  const targetMax = savedBudget != null && savedBudget > 0 ? savedBudget : highValueThreshold
  const budgetPct = Math.min(100, Math.round((cartTotal / targetMax) * 100))
  const remainingBudget = savedBudget != null ? savedBudget - cartTotal : null
  const isOverBudget = remainingBudget != null && remainingBudget < 0
  const isHighValue = cartTotal > highValueThreshold

  const orderStatusIndex = latestOrder
    ? JOURNEY_STEPS.findIndex((s) => s.key === latestOrder.status.toUpperCase())
    : -1

  return (
    <div className="min-h-[calc(100vh-6rem)] bg-gradient-to-b from-[#fff2e2] via-cream to-cream">
      {/* Warm Cream & Peach Hero Section matching approved mockup */}
      <section className="relative overflow-hidden border-b border-border-warm/50 bg-gradient-to-br from-[#fff5e7] via-[#ffebd4] to-[#ffe1be]">
        {/* Soft decorative waves */}
        <div
          className="pointer-events-none absolute -top-24 -left-24 h-72 w-72 rounded-full bg-white/50 blur-2xl"
          aria-hidden="true"
        />
        <div
          className="pointer-events-none absolute right-0 bottom-0 h-56 w-1/2 rounded-tl-[100%] bg-white/45 blur-xl"
          aria-hidden="true"
        />

        <div className="relative mx-auto max-w-7xl px-4 pt-8 pb-7 sm:px-6 sm:pt-12 sm:pb-8">
          <div className="grid items-center gap-8 lg:grid-cols-[1.15fr_0.85fr]">
            {/* Left Copy & Search */}
            <div className="text-center lg:text-left">
              <h1 className="font-display text-4xl leading-[1.08] font-extrabold tracking-tight text-charcoal sm:text-5xl lg:text-[3.5rem]">
                <span className="inline-block -rotate-1">Cravings?</span>
                <br />
                <span className="text-orange-primary">Let&apos;s find your</span>
                <br />
                <span className="relative inline-block text-orange-primary">
                  happy plate.
                  <svg
                    viewBox="0 0 220 14"
                    className="absolute -bottom-2 left-0 h-3 w-full text-amber-accent"
                    fill="none"
                    aria-hidden="true"
                  >
                    <path
                      d="M4 10 C60 3 160 3 216 9"
                      stroke="currentColor"
                      strokeWidth="4.5"
                      strokeLinecap="round"
                    />
                  </svg>
                </span>
              </h1>

              <p className="mt-5 text-sm font-semibold text-charcoal-light sm:text-base">
                Delicious food. Smart choices. Powered by Genie ✨
              </p>

              {/* Pill Search Bar */}
              <form
                onSubmit={handleSearch}
                className="mx-auto mt-6 flex max-w-lg items-center rounded-full border border-border-warm bg-white p-1.5 shadow-[0_8px_28px_-8px_rgba(31,36,33,0.14)] lg:mx-0"
              >
                <Search className="ml-3.5 h-5 w-5 shrink-0 text-charcoal-light" aria-hidden="true" />
                <input
                  type="search"
                  placeholder="Search for dishes, restaurants..."
                  value={searchText}
                  onChange={(e) => setSearchText(e.target.value)}
                  className="min-w-0 flex-1 bg-transparent px-3 py-2 text-sm font-medium text-charcoal placeholder:text-muted focus:outline-none"
                />
                <button
                  type="submit"
                  className="btn-primary shrink-0 rounded-full px-6 py-2.5 text-sm font-bold shadow-sm"
                >
                  Search
                </button>
              </form>
            </div>

            {/* Right Cute Burger Genie Mascot + Floating Food Bubbles */}
            <div className="relative mx-auto flex h-64 w-full max-w-md items-center justify-center sm:h-72">
              <FloatingFoodBubbles />

              <div className="relative z-10 flex flex-col items-center sm:flex-row sm:items-start">
                <Link
                  to="/genie"
                  className="animate-tg-float relative flex h-52 w-52 items-center justify-center rounded-full bg-white/65 p-2 shadow-[0_18px_45px_-12px_rgba(242,100,25,0.22)] backdrop-blur-xs transition hover:scale-105 sm:h-56 sm:w-56"
                  aria-label="Open Genie AI Chatbot"
                >
                  <BurgerGenieMascot mood="wave" size={196} />
                </Link>

                {/* Speech Bubble */}
                <div className="-mt-2 rounded-2xl rounded-bl-xs border border-border-warm bg-white px-4 py-2.5 shadow-lg sm:mt-4 sm:-ml-4">
                  <p className="font-display text-sm font-extrabold text-charcoal">
                    Hi! I&apos;m Genie 👋
                  </p>
                  <p className="text-xs font-medium text-muted">
                    Your food buddy!
                  </p>
                </div>
              </div>
            </div>
          </div>

          {/* Rounded Cuisine Chips Row */}
          <div
            className="mt-7 flex items-center gap-2.5 overflow-x-auto pb-1 sm:flex-wrap sm:overflow-visible"
            aria-label="Cuisine filter chips"
          >
            {CUISINE_CHIPS.map((chip) => (
              <Link
                key={chip.label}
                to={chip.to}
                className={`inline-flex shrink-0 items-center gap-1.5 rounded-full border px-4 py-2 text-xs font-bold shadow-xs transition hover:-translate-y-0.5 sm:text-sm ${
                  chip.active
                    ? 'border-orange-primary bg-orange-primary text-white shadow-[0_6px_16px_-4px_rgba(242,100,25,0.45)]'
                    : 'border-border-warm/90 bg-white text-charcoal hover:border-orange-primary/50 hover:bg-orange-soft'
                }`}
              >
                {chip.active ? (
                  <LayoutGrid className="h-4 w-4" aria-hidden="true" />
                ) : (
                  <span className="text-base" aria-hidden="true">
                    {chip.emoji}
                  </span>
                )}
                {chip.label}
              </Link>
            ))}
          </div>
        </div>
      </section>

      {/* Main Content Container */}
      <div className="mx-auto max-w-7xl space-y-6 px-4 py-7 sm:px-6 sm:py-8">
        {/* Middle Row: 4 Top Rated Restaurants + Right Scooter Status Card */}
        <section className="grid items-stretch gap-5 xl:grid-cols-[1fr_300px]">
          {/* Left: Top Rated Restaurants */}
          <div className="flex flex-col">
            <div className="mb-3.5 flex items-center justify-between gap-3">
              <h2 className="font-display flex items-center gap-2 text-xl font-extrabold text-charcoal sm:text-2xl">
                <Crown className="h-5 w-5 fill-amber-accent text-amber-accent" aria-hidden="true" />
                {activeCity ? `Top Rated in ${activeCity}` : 'Top Rated Restaurants'}
              </h2>
              <Link
                to="/restaurants"
                className="inline-flex items-center gap-1 text-xs font-bold text-orange-primary hover:underline sm:text-sm"
              >
                View All
                <ArrowRight className="h-3.5 w-3.5" aria-hidden="true" />
              </Link>
            </div>

            {loading && <LoadingSpinner label="Loading top-rated restaurants..." />}

            {error && (
              <div
                role="alert"
                className="flex items-center gap-2 rounded-2xl border border-red-200 bg-crimson-soft px-4 py-3 text-sm text-crimson"
              >
                <AlertCircle className="h-4.5 w-4.5 shrink-0" aria-hidden="true" />
                <span>{error}</span>
              </div>
            )}

            {!loading && !error && (
              <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
                {topRestaurants.map((r) => {
                  const visual = getCuisineVisual(r.cuisine)
                  return (
                    <Link
                      key={r.id}
                      to={`/restaurants/${encodeURIComponent(r.id)}`}
                      className="card-warm group flex flex-col overflow-hidden transition duration-200 hover:-translate-y-0.5 hover:shadow-[var(--shadow-card-hover)]"
                    >
                      <div
                        className={`relative flex h-32 items-center justify-center bg-gradient-to-br p-3 ${visual.gradient}`}
                      >
                        <span
                          className="text-5xl drop-shadow-md transition-transform duration-200 group-hover:scale-110"
                          aria-hidden="true"
                        >
                          {visual.emoji}
                        </span>

                        <span
                          className={`absolute top-2.5 right-2.5 inline-flex items-center gap-1 rounded-full px-2 py-0.5 text-[10px] font-bold shadow-xs ${
                            r.isOpen ? 'bg-white text-sage' : 'bg-charcoal text-cream'
                          }`}
                        >
                          <span
                            className={`h-1.5 w-1.5 rounded-full ${r.isOpen ? 'bg-sage' : 'bg-crimson'}`}
                            aria-hidden="true"
                          />
                          {r.isOpen ? 'Open' : 'Closed'}
                        </span>

                        <span className="absolute right-2.5 bottom-2.5 inline-flex items-center gap-0.5 rounded-lg bg-[#ffd43b] px-2 py-0.5 text-[11px] font-extrabold text-charcoal shadow-xs">
                          <Star className="h-3 w-3 fill-charcoal text-charcoal" aria-hidden="true" />
                          {r.rating != null ? r.rating.toFixed(1) : 'New'}
                        </span>
                      </div>

                      <div className="flex flex-1 flex-col p-3.5">
                        <h3 className="font-display truncate text-sm font-extrabold text-charcoal group-hover:text-orange-primary">
                          {r.name}
                        </h3>
                        <p className="mt-1 flex items-center gap-1 truncate text-[11px] font-medium text-muted">
                          <MapPin className="h-3 w-3 shrink-0 text-orange-primary" aria-hidden="true" />
                          {r.city} · {r.distanceKm.toFixed(1)} km
                        </p>
                        <div className="mt-2.5 flex items-center justify-between text-[11px] font-semibold text-charcoal-light">
                          <span className="inline-flex items-center gap-1">
                            <Clock className="h-3 w-3 text-muted" aria-hidden="true" />
                            {r.estimatedMinutes} min
                          </span>
                          <span>{formatINR(r.deliveryFee)} delivery</span>
                        </div>
                      </div>
                    </Link>
                  )
                })}
              </div>
            )}
          </div>

          {/* Right: Playful Scooter Order Card (uses real latestOrder or honest CTA) */}
          <div className="card-warm relative flex flex-col justify-between overflow-hidden bg-gradient-to-br from-white via-[#fff9f2] to-[#ffeed9] p-5">
            <div className="pointer-events-none absolute top-3 right-6 h-2 w-2 rounded-full bg-amber-accent" aria-hidden="true" />
            <div className="pointer-events-none absolute top-9 left-5 h-2 w-2 rotate-45 bg-orange-primary/70" aria-hidden="true" />
            <div className="pointer-events-none absolute bottom-16 right-4 h-2 w-2 rounded-full bg-sage/60" aria-hidden="true" />

            <div className="relative flex items-center justify-between gap-2">
              <div className="min-w-0 flex-1">
                {latestOrder ? (
                  <>
                    <span className="inline-flex h-10 w-10 items-center justify-center rounded-full bg-sage text-white shadow-sm">
                      <Check className="h-5 w-5" aria-hidden="true" />
                    </span>
                    <h3 className="font-display mt-3 text-lg leading-snug font-extrabold text-charcoal">
                      {latestOrder.status.toUpperCase() === 'DELIVERED'
                        ? 'Delivered with love!'
                        : latestOrder.status.toUpperCase() === 'CANCELLED'
                          ? 'Order cancelled'
                          : latestOrder.status.toUpperCase() === 'OUT_FOR_DELIVERY'
                            ? 'Yay! Your order is on its way!'
                            : `Order ${formatStatusLabel(latestOrder.status)}!`}
                    </h3>
                    <p className="mt-1 font-mono text-xs font-semibold text-muted">
                      Order #{latestOrder.orderNumber}
                    </p>
                  </>
                ) : (
                  <>
                    <span className="inline-flex h-10 w-10 items-center justify-center rounded-full bg-orange-soft text-orange-primary shadow-xs">
                      <Sparkles className="h-5 w-5" aria-hidden="true" />
                    </span>
                    <h3 className="font-display mt-3 text-lg leading-snug font-extrabold text-charcoal">
                      Ready for a tasty adventure?
                    </h3>
                    <p className="mt-1 text-xs text-muted">
                      Pick a meal or let Genie guide you safely.
                    </p>
                  </>
                )}
              </div>

              <DeliveryScooterIllustration
                size={112}
                className={
                  latestOrder && latestOrder.status !== 'DELIVERED' && latestOrder.status !== 'CANCELLED'
                    ? 'animate-tg-scooter -mr-3 shrink-0'
                    : '-mr-3 shrink-0'
                }
              />
            </div>

            {latestOrder ? (
              <Link
                to={`/orders/${encodeURIComponent(latestOrder.id)}`}
                className="btn-primary mt-5 w-full rounded-full py-2.5 text-sm font-bold shadow-md"
              >
                Track Order
                <ArrowRight className="h-4 w-4" aria-hidden="true" />
              </Link>
            ) : (
              <Link
                to={isAuthenticated ? '/genie' : '/restaurants'}
                className="btn-primary mt-5 w-full rounded-full py-2.5 text-sm font-bold shadow-md"
              >
                {isAuthenticated ? 'Ask Genie AI' : 'Explore Menu'}
                <ArrowRight className="h-4 w-4" aria-hidden="true" />
              </Link>
            )}
          </div>
        </section>

        {/* Bottom Row: Piggy-Bank Budget Progress + Horizontal Order Journey */}
        <section className="grid gap-5 lg:grid-cols-[0.8fr_1.2fr]">
          {/* Piggy Bank Budget Card */}
          <div className="card-warm flex items-center gap-4 p-5">
            <PiggyBankIllustration size={80} className="shrink-0" />
            <div className="min-w-0 flex-1">
              <div className="flex flex-wrap items-center justify-between gap-2">
                <h2 className="font-display text-base font-extrabold text-charcoal">
                  Your Budget Progress
                </h2>
                <span className="text-xs font-extrabold text-charcoal">
                  {formatINR(cartTotal)} / {formatINR(targetMax)}
                </span>
              </div>

              <div className="mt-2.5 h-3 w-full overflow-hidden rounded-full bg-orange-soft">
                <div
                  className={`h-full rounded-full transition-all duration-300 ${
                    isHighValue
                      ? 'bg-crimson'
                      : isOverBudget
                        ? 'bg-amber-500'
                        : 'bg-gradient-to-r from-orange-primary to-amber-accent'
                  }`}
                  style={{ width: `${budgetPct}%` }}
                  role="progressbar"
                  aria-valuenow={budgetPct}
                  aria-valuemin={0}
                  aria-valuemax={100}
                />
              </div>

              <div className="mt-2.5 flex flex-wrap items-center justify-between gap-2 text-xs">
                {!isAuthenticated ? (
                  <p className="text-muted">
                    <Link to="/login" className="font-bold text-orange-primary hover:underline">
                      Sign in
                    </Link>{' '}
                    to track your saved food budget.
                  </p>
                ) : isHighValue ? (
                  <p className="font-semibold text-crimson">
                    Above ₹2,000 · Extra confirmation required at checkout.
                  </p>
                ) : isOverBudget && remainingBudget != null ? (
                  <p className="font-semibold text-amber-900">
                    {formatINR(Math.abs(remainingBudget))} over your saved budget.
                  </p>
                ) : savedBudget != null && remainingBudget != null ? (
                  <p className="inline-flex items-center gap-1.5 font-semibold text-sage">
                    <span className="flex h-4 w-4 items-center justify-center rounded-full bg-sage text-white">
                      <Check className="h-2.5 w-2.5" aria-hidden="true" />
                    </span>
                    {formatINR(remainingBudget)} left · Great! You&apos;re within budget!
                  </p>
                ) : (
                  <p className="text-muted">
                    No personal budget set yet.{' '}
                    <Link to="/profile" className="font-bold text-orange-primary hover:underline">
                      Set one
                    </Link>
                  </p>
                )}
              </div>
            </div>
          </div>

          {/* Horizontal Order Journey Card */}
          <div className="card-warm flex flex-col justify-center p-5">
            <div className="mb-4 flex items-center justify-between gap-2">
              <h2 className="font-display flex items-center gap-2 text-base font-extrabold text-charcoal">
                <span aria-hidden="true">🛵</span>
                Order Journey
              </h2>
              {latestOrder ? (
                <span className="text-xs font-semibold text-muted">
                  ETA ~{latestOrder.estimatedMinutes} min
                </span>
              ) : (
                <span className="text-xs font-medium text-muted">
                  Live backend lifecycle
                </span>
              )}
            </div>

            <div className="relative">
              {/* Connecting line */}
              <div
                className="absolute top-3.5 right-6 left-6 h-1 rounded-full bg-cream-dark"
                aria-hidden="true"
              />
              {orderStatusIndex >= 0 && latestOrder?.status.toUpperCase() !== 'CANCELLED' && (
                <div
                  className="absolute top-3.5 left-6 h-1 rounded-full bg-sage transition-all duration-500"
                  style={{
                    width: `calc(${(orderStatusIndex / (JOURNEY_STEPS.length - 1)) * 100}% - 12px)`,
                  }}
                  aria-hidden="true"
                />
              )}

              <ol className="relative grid grid-cols-5 gap-1">
                {JOURNEY_STEPS.map((step, idx) => {
                  const reached = orderStatusIndex >= idx && latestOrder?.status.toUpperCase() !== 'CANCELLED'
                  const isCurrent = orderStatusIndex === idx && latestOrder?.status.toUpperCase() !== 'CANCELLED'
                  const matchedEvent = latestOrder?.timeline.find(
                    (ev) => ev.status.toUpperCase() === step.key,
                  )

                  return (
                    <li key={step.key} className="flex flex-col items-center text-center">
                      <span
                        className={`flex h-8 w-8 items-center justify-center rounded-full border-2 shadow-xs transition ${
                          isCurrent
                            ? 'scale-110 border-orange-primary bg-orange-soft text-orange-primary'
                            : reached
                              ? 'border-sage bg-sage text-white'
                              : 'border-border-warm bg-white text-muted'
                        }`}
                      >
                        {isCurrent ? (
                          <BurgerGenieMascot mood="happy" size={24} />
                        ) : reached ? (
                          <Check className="h-4 w-4" aria-hidden="true" />
                        ) : (
                          <span className="h-2 w-2 rounded-full bg-border-warm" />
                        )}
                      </span>
                      <span
                        className={`mt-2 text-[11px] font-bold sm:text-xs ${
                          isCurrent ? 'text-orange-primary' : reached ? 'text-charcoal' : 'text-muted'
                        }`}
                      >
                        {step.label}
                      </span>
                      {matchedEvent?.changedAt && (
                        <span className="mt-0.5 text-[10px] text-muted">
                          {new Date(matchedEvent.changedAt).toLocaleTimeString('en-IN', {
                            hour: '2-digit',
                            minute: '2-digit',
                          })}
                        </span>
                      )}
                    </li>
                  )
                })}
              </ol>
            </div>
          </div>
        </section>
      </div>
    </div>
  )
}
