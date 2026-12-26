import { useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import {
  AlertCircle,
  AlertTriangle,
  ArrowRight,
  Info,
  Loader2,
  Minus,
  Plus,
  ShoppingBag,
  Sparkles,
  Trash2,
} from 'lucide-react'
import { useCart } from '../context/CartContext'
import { useProfile } from '../context/ProfileContext'
import { parseApiError } from '../api/client'
import { formatINR } from '../utils/format'
import { DietBadge } from '../components/common/DietBadge'
import { AllergenTags } from '../components/common/AllergenTags'
import { LoadingSpinner } from '../components/common/LoadingSpinner'
import { EmptyState } from '../components/common/EmptyState'
import { BudgetProgressBar } from '../components/cart/BudgetProgressBar'

export function CartPage() {
  const { cart, isLoading, error: loadError, updateQuantity, removeItem, clearCart, refreshCart } =
    useCart()
  const { profile } = useProfile()
  const navigate = useNavigate()

  const [busyDishId, setBusyDishId] = useState<string | null>(null)
  const [clearing, setClearing] = useState(false)
  const [actionError, setActionError] = useState<string | null>(null)

  const handleQty = async (dishId: string, nextQty: number) => {
    setBusyDishId(dishId)
    setActionError(null)
    try {
      await updateQuantity(dishId, nextQty)
    } catch (err) {
      setActionError(parseApiError(err).message)
    } finally {
      setBusyDishId(null)
    }
  }

  const handleRemove = async (dishId: string) => {
    setBusyDishId(dishId)
    setActionError(null)
    try {
      await removeItem(dishId)
    } catch (err) {
      setActionError(parseApiError(err).message)
    } finally {
      setBusyDishId(null)
    }
  }

  const handleClear = async () => {
    setClearing(true)
    setActionError(null)
    try {
      await clearCart()
    } catch (err) {
      setActionError(parseApiError(err).message)
    } finally {
      setClearing(false)
    }
  }

  if (isLoading && !cart) {
    return <LoadingSpinner label="Loading your shopping cart..." />
  }

  const isEmpty = !cart || cart.items.length === 0

  return (
    <div className="mx-auto max-w-6xl px-4 py-6 sm:px-6 sm:py-8">
      <div className="mb-6 flex flex-wrap items-end justify-between gap-4">
        <div>
          <h1 className="font-display text-3xl font-extrabold text-charcoal">
            Your Shopping Cart
          </h1>
          <p className="mt-1 text-sm text-muted">
            Review items, dietary &amp; allergen checks, and budget before previewing your order.
          </p>
        </div>

        {!isEmpty && (
          <button
            type="button"
            disabled={clearing}
            onClick={() => void handleClear()}
            className="btn-secondary text-xs text-crimson hover:border-red-200 hover:bg-crimson-soft"
          >
            {clearing ? (
              <Loader2 className="h-4 w-4 animate-spin" aria-hidden="true" />
            ) : (
              <Trash2 className="h-4 w-4" aria-hidden="true" />
            )}
            Clear Cart
          </button>
        )}
      </div>

      {(loadError || actionError) && (
        <div
          role="alert"
          className="mb-5 flex items-center justify-between gap-3 rounded-2xl border border-red-200 bg-crimson-soft px-4 py-3 text-sm text-crimson"
        >
          <span className="flex items-center gap-2">
            <AlertCircle className="h-4 w-4 shrink-0" aria-hidden="true" />
            {actionError ?? loadError}
          </span>
          {loadError && !actionError && (
            <button
              type="button"
              onClick={() => void refreshCart()}
              className="font-bold underline"
            >
              Retry
            </button>
          )}
        </div>
      )}

      {isEmpty ? (
        <EmptyState
          title="Your cart is empty"
          description="Browse open restaurants or ask Genie AI to build a safe, budget-friendly meal for you."
          icon={<ShoppingBag className="h-7 w-7" aria-hidden="true" />}
          action={
            <div className="flex flex-wrap items-center justify-center gap-3">
              <Link to="/restaurants" className="btn-primary text-sm">
                Browse Restaurants
              </Link>
              <Link to="/genie" className="btn-secondary text-sm">
                <Sparkles className="h-4 w-4 text-orange-primary" aria-hidden="true" />
                Ask Genie AI
              </Link>
            </div>
          }
        />
      ) : (
        <div className="grid gap-6 lg:grid-cols-[1fr_360px]">
          {/* Left: Cart Items & Safety Notices */}
          <div className="space-y-4">
            {/* Restaurant Header */}
            <div className="card-warm flex flex-wrap items-center justify-between gap-3 px-5 py-4">
              <div>
                <p className="text-xs font-semibold uppercase tracking-wide text-muted">
                  Ordering from
                </p>
                <Link
                  to={`/restaurants/${encodeURIComponent(cart.restaurantId ?? '')}`}
                  className="font-display text-lg font-extrabold text-charcoal hover:text-orange-primary"
                >
                  {cart.restaurantName}
                </Link>
              </div>
              <span
                className={`rounded-full px-3 py-1 text-xs font-bold ${
                  cart.restaurantOpen
                    ? 'bg-sage-soft text-sage'
                    : 'bg-crimson-soft text-crimson'
                }`}
              >
                {cart.restaurantOpen ? 'Open for orders' : 'Currently closed'}
              </span>
            </div>

            {cart.restaurantOpen === false && (
              <div
                role="alert"
                className="flex items-start gap-2.5 rounded-2xl border border-red-200 bg-crimson-soft px-4 py-3 text-sm font-semibold text-crimson"
              >
                <AlertTriangle className="mt-0.5 h-4.5 w-4.5 shrink-0" aria-hidden="true" />
                <span>
                  This restaurant is currently closed. Checkout is blocked until it
                  reopens or you clear your cart and choose an open restaurant.
                </span>
              </div>
            )}

            {/* Line Items */}
            <div className="card-warm divide-y divide-border-warm overflow-hidden">
              {cart.items.map((item) => {
                const busy = busyDishId === item.dishId
                return (
                  <div
                    key={item.dishId}
                    className="flex flex-col gap-4 p-4 sm:flex-row sm:items-center sm:justify-between sm:p-5"
                  >
                    <div className="min-w-0 flex-1">
                      <div className="flex flex-wrap items-center gap-2">
                        <DietBadge diet={item.jainFriendly ? 'jain' : item.dietType} />
                        <span className="text-xs font-medium text-muted">
                          {formatINR(item.unitPrice)} each
                        </span>
                      </div>
                      <h2 className="font-display mt-1.5 text-base font-bold text-charcoal">
                        {item.name}
                      </h2>
                      <div className="mt-2">
                        <AllergenTags
                          allergens={item.allergens}
                          ingredientsVerified={item.ingredientsVerified}
                          userAllergens={profile?.allergens ?? []}
                          compact
                        />
                      </div>
                    </div>

                    <div className="flex items-center justify-between gap-4 sm:flex-col sm:items-end sm:gap-2.5">
                      <span className="font-display text-lg font-extrabold text-charcoal">
                        {formatINR(item.lineTotal)}
                      </span>

                      <div className="flex items-center gap-2">
                        <div className="inline-flex items-center gap-1 rounded-xl border border-border-warm bg-cream p-1">
                          <button
                            type="button"
                            disabled={busy}
                            onClick={() => void handleQty(item.dishId, item.quantity - 1)}
                            className="flex h-7 w-7 items-center justify-center rounded-lg bg-surface text-charcoal shadow-xs hover:bg-orange-soft hover:text-orange-primary disabled:opacity-50"
                            aria-label={`Decrease quantity of ${item.name}`}
                          >
                            <Minus className="h-3.5 w-3.5" aria-hidden="true" />
                          </button>
                          <span className="min-w-7 text-center text-sm font-bold text-charcoal">
                            {busy ? (
                              <Loader2 className="mx-auto h-3.5 w-3.5 animate-spin" aria-hidden="true" />
                            ) : (
                              item.quantity
                            )}
                          </span>
                          <button
                            type="button"
                            disabled={busy}
                            onClick={() => void handleQty(item.dishId, item.quantity + 1)}
                            className="flex h-7 w-7 items-center justify-center rounded-lg bg-orange-primary text-white shadow-xs hover:bg-orange-hover disabled:opacity-50"
                            aria-label={`Increase quantity of ${item.name}`}
                          >
                            <Plus className="h-3.5 w-3.5" aria-hidden="true" />
                          </button>
                        </div>

                        <button
                          type="button"
                          disabled={busy}
                          onClick={() => void handleRemove(item.dishId)}
                          className="rounded-lg p-2 text-muted transition hover:bg-crimson-soft hover:text-crimson disabled:opacity-50"
                          aria-label={`Remove ${item.name}`}
                        >
                          <Trash2 className="h-4 w-4" aria-hidden="true" />
                        </button>
                      </div>
                    </div>
                  </div>
                )
              })}
            </div>

            {/* Safety Notices from Backend */}
            {cart.safetyNotices.length > 0 && (
              <div className="rounded-2xl border border-amber-200 bg-amber-soft p-4">
                <h3 className="mb-2 flex items-center gap-1.5 text-xs font-bold uppercase tracking-wide text-amber-900">
                  <Info className="h-4 w-4" aria-hidden="true" />
                  Food Safety &amp; Budget Notices
                </h3>
                <ul className="space-y-1.5 text-xs text-amber-950">
                  {cart.safetyNotices.map((notice, idx) => (
                    <li key={idx} className="leading-relaxed">
                      • {notice}
                    </li>
                  ))}
                </ul>
              </div>
            )}
          </div>

          {/* Right: Summary & Budget Guardian */}
          <aside className="space-y-4">
            <div className="card-warm sticky top-20 p-5 sm:p-6">
              <h2 className="font-display text-lg font-extrabold text-charcoal">
                Bill Summary
              </h2>

              <dl className="mt-4 space-y-2.5 text-sm">
                <div className="flex justify-between text-charcoal-light">
                  <dt>Subtotal</dt>
                  <dd className="font-semibold">{formatINR(cart.subtotal)}</dd>
                </div>
                <div className="flex justify-between text-charcoal-light">
                  <dt>Delivery fee</dt>
                  <dd className="font-semibold">{formatINR(cart.deliveryFee)}</dd>
                </div>
                <div className="flex justify-between text-charcoal-light">
                  <dt>Taxes &amp; charges (5%)</dt>
                  <dd className="font-semibold">{formatINR(cart.taxAmount)}</dd>
                </div>
                <div className="flex justify-between border-t border-border-warm pt-3 text-base font-extrabold text-charcoal">
                  <dt>Total</dt>
                  <dd>{formatINR(cart.totalAmount)}</dd>
                </div>
              </dl>

              <div className="mt-5">
                <BudgetProgressBar
                  totalAmount={cart.totalAmount}
                  userBudget={cart.userBudget}
                  withinUserBudget={cart.withinUserBudget}
                  requiresHighValueConfirmation={cart.requiresHighValueConfirmation}
                />
              </div>

              <button
                type="button"
                disabled={cart.restaurantOpen === false}
                onClick={() => navigate('/checkout')}
                className="btn-primary mt-5 w-full py-3 text-sm"
              >
                Preview &amp; Proceed to Checkout
                <ArrowRight className="h-4 w-4" aria-hidden="true" />
              </button>

              <p className="mt-3 text-center text-[11px] text-muted">
                Next step generates a short-lived confirmation ID. No order is placed
                until you explicitly confirm.
              </p>
            </div>
          </aside>
        </div>
      )}
    </div>
  )
}
