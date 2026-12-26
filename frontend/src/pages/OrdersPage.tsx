import { useCallback, useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import {
  AlertCircle,
  ArrowRight,
  Clock,
  Package,
  RefreshCw,
} from 'lucide-react'
import { orderApi } from '../api/orderApi'
import { parseApiError } from '../api/client'
import type { OrderView } from '../types/api'
import { formatINR } from '../utils/format'
import {
  formatStatusLabel,
  formatTimestamp,
  getStatusBadgeClass,
} from '../components/order/OrderTimeline'
import { LoadingSpinner } from '../components/common/LoadingSpinner'
import { EmptyState } from '../components/common/EmptyState'

export function OrdersPage() {
  const [orders, setOrders] = useState<OrderView[]>([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)

  const loadOrders = useCallback(async () => {
    setLoading(true)
    setError(null)
    try {
      const list = await orderApi.listOrders()
      setOrders(list)
    } catch (err) {
      setError(parseApiError(err).message)
    } finally {
      setLoading(false)
    }
  }, [])

  useEffect(() => {
    void loadOrders()
  }, [loadOrders])

  return (
    <div className="mx-auto max-w-5xl px-4 py-6 sm:px-6 sm:py-8">
      <div className="mb-6 flex flex-wrap items-end justify-between gap-4">
        <div>
          <h1 className="font-display text-3xl font-extrabold text-charcoal">
            Your Orders
          </h1>
          <p className="mt-1 text-sm text-muted">
            Track live orders, review previous meals, and cancel when permitted.
          </p>
        </div>
        <button
          type="button"
          disabled={loading}
          onClick={() => void loadOrders()}
          className="btn-secondary text-xs"
        >
          <RefreshCw className={`h-4 w-4 ${loading ? 'animate-spin' : ''}`} aria-hidden="true" />
          Refresh
        </button>
      </div>

      {error && (
        <div
          role="alert"
          className="mb-5 flex items-center justify-between gap-3 rounded-2xl border border-red-200 bg-crimson-soft px-4 py-3 text-sm text-crimson"
        >
          <span className="flex items-center gap-2">
            <AlertCircle className="h-4 w-4 shrink-0" aria-hidden="true" />
            {error}
          </span>
          <button type="button" onClick={() => void loadOrders()} className="font-bold underline">
            Retry
          </button>
        </div>
      )}

      {loading ? (
        <LoadingSpinner label="Loading your order history..." />
      ) : orders.length === 0 ? (
        <EmptyState
          title="No orders yet"
          description="Once you preview and confirm your first order, it will appear here with full lifecycle tracking."
          icon={<Package className="h-7 w-7" aria-hidden="true" />}
          action={
            <Link to="/restaurants" className="btn-primary text-sm">
              Explore Restaurants
            </Link>
          }
        />
      ) : (
        <div className="space-y-4">
          {orders.map((order) => (
            <Link
              key={order.id}
              to={`/orders/${encodeURIComponent(order.id)}`}
              className="card-warm block p-5 transition hover:-translate-y-0.5 hover:border-orange-primary/40 hover:shadow-[var(--shadow-card-hover)]"
            >
              <div className="flex flex-wrap items-start justify-between gap-3">
                <div>
                  <div className="flex flex-wrap items-center gap-2">
                    <span className="font-mono text-xs font-bold text-muted">
                      {order.orderNumber}
                    </span>
                    <span
                      className={`rounded-full border px-2.5 py-0.5 text-xs font-bold ${getStatusBadgeClass(order.status)}`}
                    >
                      {formatStatusLabel(order.status)}
                    </span>
                  </div>
                  <h2 className="font-display mt-1.5 text-lg font-extrabold text-charcoal">
                    {order.restaurantName}
                  </h2>
                  <p className="mt-0.5 text-xs text-muted">
                    {order.items.map((i) => `${i.quantity}× ${i.name}`).join(', ')}
                  </p>
                </div>

                <div className="text-right">
                  <p className="font-display text-lg font-extrabold text-charcoal">
                    {formatINR(order.totalAmount)}
                  </p>
                  <p className="text-[11px] font-medium text-muted">
                    {formatTimestamp(order.placedAt)}
                  </p>
                </div>
              </div>

              <div className="mt-4 flex flex-wrap items-center justify-between gap-2 border-t border-border-warm pt-3 text-xs font-semibold">
                <span className="inline-flex items-center gap-1.5 text-muted">
                  <Clock className="h-3.5 w-3.5 text-orange-primary" aria-hidden="true" />
                  ETA ~{order.estimatedMinutes} min
                  {order.cancellable && (
                    <span className="ml-2 rounded-full bg-amber-soft px-2 py-0.5 text-[11px] font-bold text-amber-900">
                      Cancellable
                    </span>
                  )}
                </span>
                <span className="inline-flex items-center gap-1 text-orange-primary">
                  Track Order
                  <ArrowRight className="h-3.5 w-3.5" aria-hidden="true" />
                </span>
              </div>
            </Link>
          ))}
        </div>
      )}
    </div>
  )
}
