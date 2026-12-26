import { useCallback, useEffect, useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import {
  AlertCircle,
  ArrowLeft,
  CheckCircle2,
  Clock,
  Loader2,
  MapPin,
  RefreshCw,
  XCircle,
} from 'lucide-react'
import { orderApi } from '../api/orderApi'
import { parseApiError } from '../api/client'
import { useCelebration } from '../context/CelebrationContext'
import type { OrderView } from '../types/api'
import { formatINR } from '../utils/format'
import { DietBadge } from '../components/common/DietBadge'
import { LoadingSpinner } from '../components/common/LoadingSpinner'
import { EmptyState } from '../components/common/EmptyState'
import {
  OrderTimeline,
  formatStatusLabel,
  formatTimestamp,
  getStatusBadgeClass,
} from '../components/order/OrderTimeline'

export function OrderTrackingPage() {
  const { orderId = '' } = useParams<{ orderId: string }>()
  const { celebrateOrderDelivered } = useCelebration()
  const [order, setOrder] = useState<OrderView | null>(null)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)

  const [showCancelModal, setShowCancelModal] = useState(false)
  const [cancelReason, setCancelReason] = useState('')
  const [cancelling, setCancelling] = useState(false)
  const [cancelError, setCancelError] = useState<string | null>(null)
  const [toast, setToast] = useState<string | null>(null)

  const loadOrder = useCallback(async () => {
    setLoading(true)
    setError(null)
    try {
      const data = await orderApi.trackOrder(orderId)
      setOrder(data)
    } catch (err) {
      setError(parseApiError(err).message)
    } finally {
      setLoading(false)
    }
  }, [orderId])

  useEffect(() => {
    void loadOrder()
  }, [loadOrder])

  useEffect(() => {
    if (order && order.status.toUpperCase() === 'DELIVERED') {
      celebrateOrderDelivered(order.id, order.orderNumber)
    }
  }, [order, celebrateOrderDelivered])

  const handleCancelOrder = async () => {
    if (!order) return
    setCancelling(true)
    setCancelError(null)
    try {
      const updated = await orderApi.cancelOrder(order.id, cancelReason)
      setOrder(updated)
      setShowCancelModal(false)
      setCancelReason('')
      setToast('Your order has been cancelled.')
    } catch (err) {
      setCancelError(parseApiError(err).message)
    } finally {
      setCancelling(false)
    }
  }

  if (loading && !order) {
    return <LoadingSpinner label="Loading live order tracking..." />
  }

  if (error && !order) {
    return (
      <div className="mx-auto max-w-3xl px-4 py-10 sm:px-6">
        <EmptyState
          title="Order not found"
          description={error}
          icon={<AlertCircle className="h-7 w-7" aria-hidden="true" />}
          action={
            <Link to="/orders" className="btn-primary text-sm">
              Back to Orders
            </Link>
          }
        />
      </div>
    )
  }

  if (!order) return null

  return (
    <div className="mx-auto max-w-5xl px-4 py-6 sm:px-6 sm:py-8">
      <div className="mb-4 flex flex-wrap items-center justify-between gap-3">
        <Link
          to="/orders"
          className="inline-flex items-center gap-1.5 text-sm font-semibold text-charcoal-light hover:text-orange-primary"
        >
          <ArrowLeft className="h-4 w-4" aria-hidden="true" />
          Back to orders
        </Link>

        <button
          type="button"
          disabled={loading}
          onClick={() => void loadOrder()}
          className="btn-secondary py-2 text-xs"
        >
          <RefreshCw className={`h-3.5 w-3.5 ${loading ? 'animate-spin' : ''}`} aria-hidden="true" />
          Refresh Status
        </button>
      </div>

      {toast && (
        <div
          role="status"
          className="mb-5 flex items-center gap-2 rounded-2xl border border-green-200 bg-sage-soft px-4 py-3 text-sm font-semibold text-sage"
        >
          <CheckCircle2 className="h-4 w-4 shrink-0" aria-hidden="true" />
          <span>{toast}</span>
        </div>
      )}

      {/* Header Card */}
      <section className="card-warm mb-6 p-6">
        <div className="flex flex-wrap items-start justify-between gap-4">
          <div>
            <div className="flex flex-wrap items-center gap-2">
              <span className="font-mono text-xs font-bold text-muted">
                {order.orderNumber}
              </span>
              <span
                className={`rounded-full border px-3 py-0.5 text-xs font-bold ${getStatusBadgeClass(order.status)}`}
              >
                {formatStatusLabel(order.status)}
              </span>
            </div>
            <h1 className="font-display mt-2 text-2xl font-extrabold text-charcoal sm:text-3xl">
              {order.restaurantName}
            </h1>
            <div className="mt-2 flex flex-wrap items-center gap-4 text-xs font-medium text-muted">
              <span className="inline-flex items-center gap-1">
                <MapPin className="h-3.5 w-3.5 text-orange-primary" aria-hidden="true" />
                {order.deliveryAddress}
              </span>
              <span className="inline-flex items-center gap-1">
                <Clock className="h-3.5 w-3.5 text-sage" aria-hidden="true" />
                ETA ~{order.estimatedMinutes} min
              </span>
              <span>Placed {formatTimestamp(order.placedAt)}</span>
            </div>
          </div>

          <div className="flex flex-col items-start gap-2 sm:items-end">
            <span className="font-display text-2xl font-extrabold text-charcoal">
              {formatINR(order.totalAmount)}
            </span>
            {order.cancellable ? (
              <button
                type="button"
                onClick={() => {
                  setCancelError(null)
                  setShowCancelModal(true)
                }}
                className="btn-secondary border-red-200 py-1.5 text-xs text-crimson hover:bg-crimson-soft"
              >
                <XCircle className="h-4 w-4" aria-hidden="true" />
                Cancel Order
              </button>
            ) : (
              <span className="text-[11px] font-medium text-muted">
                Cancellation closed in {formatStatusLabel(order.status)}
              </span>
            )}
          </div>
        </div>

        {order.cancellationReason && (
          <div className="mt-4 rounded-xl border border-red-200 bg-crimson-soft px-3.5 py-2.5 text-xs font-semibold text-crimson">
            Cancellation reason: {order.cancellationReason}
          </div>
        )}
      </section>

      {/* Lifecycle Timeline */}
      <section className="card-warm mb-6 p-6">
        <h2 className="font-display mb-4 text-lg font-extrabold text-charcoal">
          Live Order Lifecycle
        </h2>
        <OrderTimeline status={order.status} timeline={order.timeline} />
      </section>

      {/* Receipt */}
      <section className="card-warm p-6">
        <h2 className="font-display mb-4 text-lg font-extrabold text-charcoal">
          Order Receipt
        </h2>

        <ul className="divide-y divide-border-warm">
          {order.items.map((item) => (
            <li key={`${item.dishId}-${item.name}`} className="flex items-start justify-between gap-3 py-3">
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

        <dl className="mt-4 space-y-2 border-t border-border-warm pt-4 text-sm">
          <div className="flex justify-between text-charcoal-light">
            <dt>Subtotal</dt>
            <dd className="font-semibold">{formatINR(order.subtotal)}</dd>
          </div>
          <div className="flex justify-between text-charcoal-light">
            <dt>Delivery fee</dt>
            <dd className="font-semibold">{formatINR(order.deliveryFee)}</dd>
          </div>
          <div className="flex justify-between text-charcoal-light">
            <dt>Taxes (5%)</dt>
            <dd className="font-semibold">{formatINR(order.taxAmount)}</dd>
          </div>
          <div className="flex justify-between border-t border-border-warm pt-3 text-base font-extrabold text-charcoal">
            <dt>Total paid</dt>
            <dd>{formatINR(order.totalAmount)}</dd>
          </div>
        </dl>
      </section>

      {/* Cancel Order Modal */}
      {showCancelModal && (
        <div
          className="fixed inset-0 z-50 flex items-center justify-center bg-charcoal/55 p-4 backdrop-blur-xs"
          role="dialog"
          aria-modal="true"
          aria-labelledby="cancel-modal-title"
          onClick={() => setShowCancelModal(false)}
        >
          <div
            className="card-warm w-full max-w-md bg-surface p-6"
            onClick={(e) => e.stopPropagation()}
          >
            <h3
              id="cancel-modal-title"
              className="font-display text-lg font-extrabold text-charcoal"
            >
              Cancel order {order.orderNumber}?
            </h3>
            <p className="mt-1.5 text-sm text-muted">
              Cancellation is permitted only while the order is in PLACED or ACCEPTED status.
            </p>

            <label
              htmlFor="cancel-reason"
              className="mt-4 mb-1.5 block text-xs font-bold text-charcoal"
            >
              Reason (optional)
            </label>
            <textarea
              id="cancel-reason"
              rows={2}
              placeholder="e.g. Ordered by mistake / changed plans"
              value={cancelReason}
              onChange={(e) => setCancelReason(e.target.value)}
              className="input-warm resize-none text-sm"
            />

            {cancelError && (
              <div
                role="alert"
                className="mt-3 rounded-xl border border-red-200 bg-crimson-soft px-3 py-2 text-xs font-semibold text-crimson"
              >
                {cancelError}
              </div>
            )}

            <div className="mt-5 flex items-center justify-end gap-2.5">
              <button
                type="button"
                disabled={cancelling}
                onClick={() => setShowCancelModal(false)}
                className="btn-secondary text-sm"
              >
                Keep Order
              </button>
              <button
                type="button"
                disabled={cancelling}
                onClick={() => void handleCancelOrder()}
                className="inline-flex items-center justify-center gap-2 rounded-xl bg-crimson px-4 py-2.5 text-sm font-semibold text-white transition hover:bg-red-800 disabled:opacity-55"
              >
                {cancelling ? (
                  <>
                    <Loader2 className="h-4 w-4 animate-spin" aria-hidden="true" />
                    Cancelling...
                  </>
                ) : (
                  'Yes, Cancel Order'
                )}
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  )
}
