import { useCallback, useEffect, useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import {
  AlertCircle,
  AlertTriangle,
  ArrowLeft,
  CheckCircle2,
  Clock,
  Info,
  Loader2,
  MapPin,
  RefreshCw,
  ShieldAlert,
  ShieldCheck,
} from 'lucide-react'
import { orderApi } from '../api/orderApi'
import { parseApiError } from '../api/client'
import { useCart } from '../context/CartContext'
import { useProfile } from '../context/ProfileContext'
import { useCelebration } from '../context/CelebrationContext'
import type { PreviewResponse } from '../types/api'
import { formatINR } from '../utils/format'
import { DietBadge } from '../components/common/DietBadge'
import { LoadingSpinner } from '../components/common/LoadingSpinner'
import { EmptyState } from '../components/common/EmptyState'
import { BudgetProgressBar } from '../components/cart/BudgetProgressBar'

function formatCountdown(secondsLeft: number): string {
  const safe = Math.max(0, secondsLeft)
  const m = Math.floor(safe / 60)
  const s = safe % 60
  return `${String(m).padStart(2, '0')}:${String(s).padStart(2, '0')}`
}

export function CheckoutPage() {
  const navigate = useNavigate()
  const { cart, refreshCart } = useCart()
  const { profile } = useProfile()
  const { celebrateOrderPlaced } = useCelebration()

  const [deliveryAddress, setDeliveryAddress] = useState('')
  const [preview, setPreview] = useState<PreviewResponse | null>(null)
  const [loadingPreview, setLoadingPreview] = useState(false)
  const [previewError, setPreviewError] = useState<string | null>(null)

  const [secondsLeft, setSecondsLeft] = useState(0)
  const [userConfirmed, setUserConfirmed] = useState(false)
  const [highValueConfirmed, setHighValueConfirmed] = useState(false)
  const [placing, setPlacing] = useState(false)
  const [placeError, setPlaceError] = useState<string | null>(null)

  useEffect(() => {
    if (profile?.deliveryAddress && !deliveryAddress) {
      setDeliveryAddress(profile.deliveryAddress)
    }
  }, [profile?.deliveryAddress, deliveryAddress])

  const generatePreview = useCallback(
    async (addressOverride?: string) => {
      setLoadingPreview(true)
      setPreviewError(null)
      setPlaceError(null)
      setUserConfirmed(false)
      setHighValueConfirmed(false)

      try {
        const res = await orderApi.previewOrder({
          deliveryAddress: (addressOverride ?? deliveryAddress).trim() || undefined,
          userCity: profile?.city || undefined,
        })
        setPreview(res)
        if (res.deliveryAddress) {
          setDeliveryAddress(res.deliveryAddress)
        }
        const remaining = Math.max(
          0,
          Math.floor((new Date(res.expiresAt).getTime() - Date.now()) / 1000),
        )
        setSecondsLeft(remaining)
      } catch (err) {
        setPreview(null)
        setPreviewError(parseApiError(err).message)
      } finally {
        setLoadingPreview(false)
      }
    },
    [deliveryAddress, profile?.city],
  )

  useEffect(() => {
    if (cart && cart.items.length > 0 && !preview && !loadingPreview && !previewError) {
      void generatePreview(profile?.deliveryAddress ?? '')
    }
  }, [cart, preview, loadingPreview, previewError, profile?.deliveryAddress, generatePreview])

  useEffect(() => {
    if (!preview) return
    const interval = window.setInterval(() => {
      const diff = Math.max(
        0,
        Math.floor((new Date(preview.expiresAt).getTime() - Date.now()) / 1000),
      )
      setSecondsLeft(diff)
    }, 1000)
    return () => window.clearInterval(interval)
  }, [preview])

  const isExpired = preview != null && secondsLeft <= 0
  const needsHighVal = Boolean(preview?.requiresHighValueConfirmation)
  const canPlace =
    preview != null &&
    !isExpired &&
    !placing &&
    deliveryAddress.trim().length > 0 &&
    userConfirmed &&
    (!needsHighVal || highValueConfirmed)

  const handlePlaceOrder = async () => {
    if (!preview || !canPlace) return
    setPlacing(true)
    setPlaceError(null)
    try {
      const order = await orderApi.placeOrder({
        confirmationId: preview.confirmationId,
        userConfirmed: true,
        highValueConfirmed: needsHighVal ? highValueConfirmed : false,
        deliveryAddress: deliveryAddress.trim(),
      })
      celebrateOrderPlaced(order.orderNumber)
      await refreshCart()
      navigate(`/orders/${encodeURIComponent(order.id)}`, { replace: true })
    } catch (err) {
      setPlaceError(parseApiError(err).message)
    } finally {
      setPlacing(false)
    }
  }

  if (cart && cart.items.length === 0 && !preview) {
    return (
      <div className="mx-auto max-w-3xl px-4 py-10 sm:px-6">
        <EmptyState
          title="Nothing to check out"
          description="Add safe dishes to your cart before previewing and placing an order."
          action={
            <Link to="/restaurants" className="btn-primary text-sm">
              Browse Restaurants
            </Link>
          }
        />
      </div>
    )
  }

  return (
    <div className="mx-auto max-w-5xl px-4 py-6 sm:px-6 sm:py-8">
      <Link
        to="/cart"
        className="mb-4 inline-flex items-center gap-1.5 text-sm font-semibold text-charcoal-light hover:text-orange-primary"
      >
        <ArrowLeft className="h-4 w-4" aria-hidden="true" />
        Back to cart
      </Link>

      <div className="mb-6 flex flex-wrap items-end justify-between gap-4">
        <div>
          <h1 className="font-display text-3xl font-extrabold text-charcoal">
            Order Preview &amp; Confirmation
          </h1>
          <p className="mt-1 text-sm text-muted">
            Verify your delivery details, totals, and safety checks before placing your order.
          </p>
        </div>

        {preview && (
          <div
            className={`inline-flex items-center gap-2 rounded-full border px-3.5 py-1.5 text-xs font-bold ${
              isExpired
                ? 'border-crimson bg-crimson-soft text-crimson'
                : secondsLeft <= 60
                  ? 'border-amber-300 bg-amber-soft text-amber-900'
                  : 'border-green-200 bg-sage-soft text-sage'
            }`}
            role="timer"
            aria-live="polite"
          >
            <Clock className="h-4 w-4" aria-hidden="true" />
            {isExpired
              ? 'Preview expired — refresh required'
              : `Confirmation valid for ${formatCountdown(secondsLeft)}`}
          </div>
        )}
      </div>

      {previewError && (
        <div
          role="alert"
          className="mb-6 flex flex-wrap items-center justify-between gap-3 rounded-2xl border border-red-200 bg-crimson-soft px-4 py-3 text-sm text-crimson"
        >
          <span className="flex items-center gap-2">
            <AlertCircle className="h-4 w-4 shrink-0" aria-hidden="true" />
            {previewError}
          </span>
          <button
            type="button"
            onClick={() => void generatePreview()}
            className="btn-secondary py-1.5 text-xs"
          >
            <RefreshCw className="h-3.5 w-3.5" aria-hidden="true" />
            Retry Preview
          </button>
        </div>
      )}

      {loadingPreview && !preview && (
        <LoadingSpinner label="Validating cart safety rules and generating confirmation token..." />
      )}

      {preview && (
        <div className="grid gap-6 lg:grid-cols-[1fr_380px]">
          {/* Left: Delivery & Items */}
          <div className="space-y-5">
            <section className="card-warm p-5 sm:p-6">
              <div className="mb-3 flex items-center justify-between gap-2">
                <h2 className="font-display flex items-center gap-2 text-lg font-bold text-charcoal">
                  <MapPin className="h-5 w-5 text-orange-primary" aria-hidden="true" />
                  Delivery Address
                </h2>
                <button
                  type="button"
                  disabled={loadingPreview}
                  onClick={() => void generatePreview()}
                  className="inline-flex items-center gap-1 text-xs font-bold text-orange-primary hover:underline disabled:opacity-50"
                >
                  <RefreshCw className={`h-3.5 w-3.5 ${loadingPreview ? 'animate-spin' : ''}`} aria-hidden="true" />
                  Refresh Preview
                </button>
              </div>

              <textarea
                rows={2}
                value={deliveryAddress}
                onChange={(e) => setDeliveryAddress(e.target.value)}
                placeholder="Enter complete delivery address..."
                className="input-warm resize-none text-sm"
              />

              <div className="mt-3 flex flex-wrap items-center gap-4 text-xs font-medium text-muted">
                <span>From: <strong className="text-charcoal">{preview.restaurantName}</strong></span>
                <span>Distance: <strong className="text-charcoal">{preview.distanceKm.toFixed(1)} km</strong></span>
                <span>Estimated ETA: <strong className="text-sage">~{preview.estimatedMinutes} min</strong></span>
              </div>
            </section>

            <section className="card-warm p-5 sm:p-6">
              <h2 className="font-display mb-4 text-lg font-bold text-charcoal">
                Order Items ({preview.items.length})
              </h2>
              <ul className="divide-y divide-border-warm">
                {preview.items.map((item) => (
                  <li key={item.dishId} className="flex items-start justify-between gap-3 py-3">
                    <div>
                      <p className="text-sm font-bold text-charcoal">
                        {item.quantity} × {item.name}
                      </p>
                      <div className="mt-1 flex flex-wrap items-center gap-2">
                        <DietBadge diet={item.dietType} />
                        <span className="text-xs text-muted">
                          {formatINR(item.unitPrice)} each
                        </span>
                      </div>
                    </div>
                    <span className="text-sm font-bold text-charcoal">
                      {formatINR(item.lineTotal)}
                    </span>
                  </li>
                ))}
              </ul>
            </section>

            {preview.safetyNotices.length > 0 && (
              <div className="rounded-2xl border border-amber-200 bg-amber-soft p-4">
                <h3 className="mb-2 flex items-center gap-1.5 text-xs font-bold uppercase tracking-wide text-amber-900">
                  <Info className="h-4 w-4" aria-hidden="true" />
                  Safety &amp; Ingredient Notices
                </h3>
                <ul className="space-y-1 text-xs text-amber-950">
                  {preview.safetyNotices.map((n, i) => (
                    <li key={i}>• {n}</li>
                  ))}
                </ul>
              </div>
            )}
          </div>

          {/* Right: Totals & Explicit Confirmation */}
          <aside>
            <div className="card-warm sticky top-20 p-5 sm:p-6">
              <h2 className="font-display text-lg font-extrabold text-charcoal">
                Final Summary
              </h2>

              <dl className="mt-4 space-y-2 text-sm">
                <div className="flex justify-between text-charcoal-light">
                  <dt>Subtotal</dt>
                  <dd className="font-semibold">{formatINR(preview.subtotal)}</dd>
                </div>
                <div className="flex justify-between text-charcoal-light">
                  <dt>Delivery fee</dt>
                  <dd className="font-semibold">{formatINR(preview.deliveryFee)}</dd>
                </div>
                <div className="flex justify-between text-charcoal-light">
                  <dt>Taxes (5%)</dt>
                  <dd className="font-semibold">{formatINR(preview.taxAmount)}</dd>
                </div>
                <div className="flex justify-between border-t border-border-warm pt-3 text-lg font-extrabold text-charcoal">
                  <dt>Total payable</dt>
                  <dd>{formatINR(preview.totalAmount)}</dd>
                </div>
              </dl>

              <div className="mt-4">
                <BudgetProgressBar
                  totalAmount={preview.totalAmount}
                  userBudget={preview.userBudget}
                  withinUserBudget={preview.withinUserBudget}
                  requiresHighValueConfirmation={needsHighVal}
                />
              </div>

              <div className="mt-4 rounded-xl border border-border-warm bg-cream px-3 py-2 text-[11px] text-muted">
                Confirmation ID:{' '}
                <code className="font-mono font-semibold text-charcoal">
                  {preview.confirmationId.slice(0, 13)}…
                </code>
                <span className="ml-1">(single-use)</span>
              </div>

              {/* Explicit User Confirmation Checkboxes */}
              <div className="mt-4 space-y-3">
                <label className="flex cursor-pointer items-start gap-2.5 rounded-xl border border-border-warm bg-surface p-3 text-xs font-medium text-charcoal">
                  <input
                    type="checkbox"
                    checked={userConfirmed}
                    onChange={(e) => setUserConfirmed(e.target.checked)}
                    className="mt-0.5 h-4 w-4 shrink-0 accent-orange-primary"
                  />
                  <span>
                    I have reviewed the items, allergen notices, ETA (~
                    {preview.estimatedMinutes} min), and total of{' '}
                    <strong>{formatINR(preview.totalAmount)}</strong>.
                  </span>
                </label>

                {needsHighVal && (
                  <label className="flex cursor-pointer items-start gap-2.5 rounded-xl border-2 border-crimson/50 bg-crimson-soft p-3 text-xs font-semibold text-crimson">
                    <input
                      type="checkbox"
                      checked={highValueConfirmed}
                      onChange={(e) => setHighValueConfirmed(e.target.checked)}
                      className="mt-0.5 h-4 w-4 shrink-0 accent-crimson"
                    />
                    <span className="flex items-start gap-1.5">
                      <ShieldAlert className="mt-0.5 h-4 w-4 shrink-0" aria-hidden="true" />
                      High-value confirmation: I explicitly confirm placing this order
                      above ₹2,000 ({formatINR(preview.totalAmount)}).
                    </span>
                  </label>
                )}
              </div>

              {isExpired && (
                <div className="mt-4 flex items-start gap-2 rounded-xl border border-red-200 bg-crimson-soft p-3 text-xs font-semibold text-crimson">
                  <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0" aria-hidden="true" />
                  <span>
                    This confirmation token has expired. Refresh preview to generate a
                    fresh token before placing your order.
                  </span>
                </div>
              )}

              {placeError && (
                <div
                  role="alert"
                  className="mt-4 flex items-start gap-2 rounded-xl border border-red-200 bg-crimson-soft p-3 text-xs font-semibold text-crimson"
                >
                  <AlertCircle className="mt-0.5 h-4 w-4 shrink-0" aria-hidden="true" />
                  <span>{placeError}</span>
                </div>
              )}

              {isExpired ? (
                <button
                  type="button"
                  onClick={() => void generatePreview()}
                  className="btn-primary mt-5 w-full py-3 text-sm"
                >
                  <RefreshCw className="h-4 w-4" aria-hidden="true" />
                  Refresh Order Preview
                </button>
              ) : (
                <button
                  type="button"
                  disabled={!canPlace}
                  onClick={() => void handlePlaceOrder()}
                  className="btn-primary mt-5 w-full py-3 text-sm"
                >
                  {placing ? (
                    <>
                      <Loader2 className="h-4 w-4 animate-spin" aria-hidden="true" />
                      Placing Order...
                    </>
                  ) : (
                    <>
                      <CheckCircle2 className="h-4 w-4" aria-hidden="true" />
                      Confirm &amp; Place Order
                    </>
                  )}
                </button>
              )}

              <p className="mt-3 flex items-center justify-center gap-1 text-[11px] text-muted">
                <ShieldCheck className="h-3.5 w-3.5 text-sage" aria-hidden="true" />
                Protected by atomic single-use confirmation token
              </p>
            </div>
          </aside>
        </div>
      )}
    </div>
  )
}
