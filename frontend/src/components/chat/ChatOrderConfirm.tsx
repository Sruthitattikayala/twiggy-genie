import { useEffect, useState } from 'react'
import {
  AlertCircle,
  AlertTriangle,
  CheckCircle2,
  Clock,
  Loader2,
  RefreshCw,
  ShieldAlert,
} from 'lucide-react'
import type { OrderView, PreviewResponse } from '../../types/api'
import { orderApi } from '../../api/orderApi'
import { parseApiError } from '../../api/client'
import { formatINR } from '../../utils/format'

interface ChatOrderConfirmProps {
  preview: PreviewResponse
  onOrderPlaced: (order: OrderView) => void
  onRequestRefreshPreview: () => void
}

function formatTimer(sec: number): string {
  const safe = Math.max(0, sec)
  return `${String(Math.floor(safe / 60)).padStart(2, '0')}:${String(safe % 60).padStart(2, '0')}`
}

export function ChatOrderConfirm({
  preview,
  onOrderPlaced,
  onRequestRefreshPreview,
}: ChatOrderConfirmProps) {
  const [secondsLeft, setSecondsLeft] = useState(() =>
    Math.max(0, Math.floor((new Date(preview.expiresAt).getTime() - Date.now()) / 1000)),
  )
  const [userConfirmed, setUserConfirmed] = useState(false)
  const [highValueConfirmed, setHighValueConfirmed] = useState(false)
  const [placing, setPlacing] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [placedOrder, setPlacedOrder] = useState<OrderView | null>(null)

  useEffect(() => {
    const interval = window.setInterval(() => {
      setSecondsLeft(
        Math.max(0, Math.floor((new Date(preview.expiresAt).getTime() - Date.now()) / 1000)),
      )
    }, 1000)
    return () => window.clearInterval(interval)
  }, [preview.expiresAt])

  const isExpired = secondsLeft <= 0
  const needsHighVal = preview.requiresHighValueConfirmation
  const canPlace =
    !isExpired &&
    !placing &&
    !placedOrder &&
    userConfirmed &&
    (!needsHighVal || highValueConfirmed)

  const handleConfirm = async () => {
    if (!canPlace) return
    setPlacing(true)
    setError(null)
    try {
      const order = await orderApi.placeOrder({
        confirmationId: preview.confirmationId,
        userConfirmed: true,
        highValueConfirmed: needsHighVal ? highValueConfirmed : false,
        deliveryAddress: preview.deliveryAddress,
      })
      setPlacedOrder(order)
      onOrderPlaced(order)
    } catch (err) {
      setError(parseApiError(err).message)
    } finally {
      setPlacing(false)
    }
  }

  if (placedOrder) {
    return (
      <div className="ml-10 rounded-2xl border border-green-200 bg-sage-soft p-4 text-sm text-sage">
        <p className="flex items-center gap-2 font-bold">
          <CheckCircle2 className="h-4.5 w-4.5" aria-hidden="true" />
          Order {placedOrder.orderNumber} placed ({placedOrder.status})
        </p>
        <p className="mt-1 text-xs">
          Total: {formatINR(placedOrder.totalAmount)} · ETA ~{placedOrder.estimatedMinutes} min
        </p>
      </div>
    )
  }

  return (
    <div className="ml-10 max-w-lg rounded-2xl border-2 border-orange-primary/40 bg-surface p-4 shadow-sm">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <h3 className="font-display text-sm font-extrabold text-charcoal">
          Order Preview · {preview.restaurantName}
        </h3>
        <span
          className={`inline-flex items-center gap-1 rounded-full px-2 py-0.5 text-[11px] font-bold ${
            isExpired
              ? 'bg-crimson-soft text-crimson'
              : 'bg-sage-soft text-sage'
          }`}
        >
          <Clock className="h-3 w-3" aria-hidden="true" />
          {isExpired ? 'Expired' : formatTimer(secondsLeft)}
        </span>
      </div>

      <ul className="mt-2.5 divide-y divide-border-warm/70 text-xs">
        {preview.items.map((item) => (
          <li key={item.dishId} className="flex justify-between py-1.5">
            <span className="text-charcoal">
              {item.quantity}× {item.name}
            </span>
            <span className="font-semibold text-charcoal">{formatINR(item.lineTotal)}</span>
          </li>
        ))}
      </ul>

      <div className="mt-2 flex items-center justify-between border-t border-border-warm pt-2 text-sm font-extrabold text-charcoal">
        <span>Total (incl. delivery &amp; tax)</span>
        <span>{formatINR(preview.totalAmount)}</span>
      </div>
      <p className="mt-1 text-[11px] text-muted">
        Deliver to: {preview.deliveryAddress} · ETA ~{preview.estimatedMinutes} min
      </p>

      <div className="mt-3 space-y-2">
        <label className="flex cursor-pointer items-start gap-2 rounded-xl border border-border-warm bg-cream/60 p-2.5 text-xs text-charcoal">
          <input
            type="checkbox"
            checked={userConfirmed}
            onChange={(e) => setUserConfirmed(e.target.checked)}
            className="mt-0.5 h-3.5 w-3.5 shrink-0 accent-orange-primary"
          />
          <span>I explicitly confirm this order and total of {formatINR(preview.totalAmount)}.</span>
        </label>

        {needsHighVal && (
          <label className="flex cursor-pointer items-start gap-2 rounded-xl border border-crimson/50 bg-crimson-soft p-2.5 text-xs font-semibold text-crimson">
            <input
              type="checkbox"
              checked={highValueConfirmed}
              onChange={(e) => setHighValueConfirmed(e.target.checked)}
              className="mt-0.5 h-3.5 w-3.5 shrink-0 accent-crimson"
            />
            <span className="flex items-start gap-1">
              <ShieldAlert className="mt-0.5 h-3.5 w-3.5 shrink-0" aria-hidden="true" />
              High-value confirmation: order exceeds ₹2,000.
            </span>
          </label>
        )}
      </div>

      {isExpired && (
        <p className="mt-2.5 flex items-center gap-1.5 text-xs font-semibold text-crimson">
          <AlertTriangle className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
          Preview token expired. Please request a fresh preview.
        </p>
      )}

      {error && (
        <p role="alert" className="mt-2.5 flex items-center gap-1.5 text-xs font-semibold text-crimson">
          <AlertCircle className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
          {error}
        </p>
      )}

      <div className="mt-3 flex justify-end gap-2">
        {isExpired ? (
          <button
            type="button"
            onClick={onRequestRefreshPreview}
            className="btn-primary px-3.5 py-2 text-xs"
          >
            <RefreshCw className="h-3.5 w-3.5" aria-hidden="true" />
            Refresh Preview
          </button>
        ) : (
          <button
            type="button"
            disabled={!canPlace}
            onClick={() => void handleConfirm()}
            className="btn-primary px-4 py-2 text-xs"
          >
            {placing ? (
              <>
                <Loader2 className="h-3.5 w-3.5 animate-spin" aria-hidden="true" />
                Placing...
              </>
            ) : (
              <>
                <CheckCircle2 className="h-3.5 w-3.5" aria-hidden="true" />
                Confirm &amp; Place Order
              </>
            )}
          </button>
        )}
      </div>
    </div>
  )
}
