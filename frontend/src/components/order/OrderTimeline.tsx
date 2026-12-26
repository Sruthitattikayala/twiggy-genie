import {
  CheckCircle2,
  ChefHat,
  Clock,
  PackageCheck,
  ShoppingBag,
  Truck,
  XCircle,
} from 'lucide-react'
import type { StatusEvent } from '../../types/api'
import { DeliveryScooterIllustration } from '../illustrations/DeliveryScooterIllustration'

const LIFECYCLE_STEPS = [
  { key: 'PLACED', label: 'Placed', icon: ShoppingBag },
  { key: 'ACCEPTED', label: 'Accepted', icon: CheckCircle2 },
  { key: 'PREPARING', label: 'Preparing', icon: ChefHat },
  { key: 'OUT_FOR_DELIVERY', label: 'Out for Delivery', icon: Truck },
  { key: 'DELIVERED', label: 'Delivered', icon: PackageCheck },
] as const

export function getStatusBadgeClass(status: string): string {
  switch (status.toUpperCase()) {
    case 'DELIVERED':
      return 'border-green-200 bg-sage-soft text-sage'
    case 'CANCELLED':
      return 'border-red-200 bg-crimson-soft text-crimson'
    case 'OUT_FOR_DELIVERY':
      return 'border-orange-primary/30 bg-orange-soft text-orange-primary'
    case 'PREPARING':
    case 'ACCEPTED':
      return 'border-amber-200 bg-amber-soft text-amber-900'
    default:
      return 'border-blue-200 bg-info-soft text-info'
  }
}

export function formatStatusLabel(status: string): string {
  return status
    .replace(/_/g, ' ')
    .toLowerCase()
    .replace(/\b\w/g, (ch) => ch.toUpperCase())
}

export function formatTimestamp(iso: string | null | undefined): string {
  if (!iso) return ''
  const date = new Date(iso)
  if (Number.isNaN(date.getTime())) return iso
  return new Intl.DateTimeFormat('en-IN', {
    dateStyle: 'medium',
    timeStyle: 'short',
  }).format(date)
}

interface OrderTimelineProps {
  status: string
  timeline: StatusEvent[]
}

export function OrderTimeline({ status, timeline }: OrderTimelineProps) {
  const upperStatus = status.toUpperCase()
  const isCancelled = upperStatus === 'CANCELLED'
  const activeIndex = LIFECYCLE_STEPS.findIndex((s) => s.key === upperStatus)

  const eventByStatus = new Map<string, StatusEvent>()
  for (const ev of timeline) {
    eventByStatus.set(ev.status.toUpperCase(), ev)
  }

  return (
    <div className="space-y-6">
      {!isCancelled && (
        <div className="flex flex-col items-center justify-between gap-3 rounded-2xl border border-border-warm bg-gradient-to-r from-cream via-orange-soft/50 to-amber-soft/40 px-5 py-3.5 sm:flex-row">
          <div>
            <p className="font-display text-sm font-extrabold text-charcoal">
              {upperStatus === 'DELIVERED'
                ? 'Delivered with love! Enjoy your meal! ❤️'
                : upperStatus === 'OUT_FOR_DELIVERY'
                  ? 'Genie rider is zooming your way!'
                  : `Order status: ${formatStatusLabel(upperStatus)}`}
            </p>
            <p className="text-xs text-muted">
              Live status reported directly by the Twiggy Genie backend.
            </p>
          </div>
          <DeliveryScooterIllustration
            size={104}
            className={upperStatus === 'DELIVERED' ? '' : 'animate-tg-scooter'}
          />
        </div>
      )}

      {isCancelled ? (
        <div className="flex items-start gap-3 rounded-2xl border border-red-200 bg-crimson-soft p-4 text-crimson">
          <XCircle className="mt-0.5 h-6 w-6 shrink-0" aria-hidden="true" />
          <div>
            <h3 className="font-display text-base font-bold">Order Cancelled</h3>
            <p className="mt-0.5 text-sm">
              This order was cancelled and will not be prepared or delivered.
            </p>
          </div>
        </div>
      ) : (
        <ol className="grid gap-3 sm:grid-cols-5" aria-label="Order delivery progress">
          {LIFECYCLE_STEPS.map((step, idx) => {
            const Icon = step.icon
            const reached = activeIndex >= idx
            const isCurrent = activeIndex === idx
            const event = eventByStatus.get(step.key)

            return (
              <li
                key={step.key}
                className={`relative flex flex-col items-center rounded-2xl border p-3.5 text-center transition ${
                  isCurrent
                    ? 'border-orange-primary bg-orange-soft shadow-xs'
                    : reached
                      ? 'border-green-200 bg-sage-soft/70'
                      : 'border-border-warm bg-cream/60 opacity-65'
                }`}
              >
                <span
                  className={`flex h-10 w-10 items-center justify-center rounded-xl ${
                    isCurrent
                      ? 'bg-orange-primary text-white'
                      : reached
                        ? 'bg-sage text-white'
                        : 'bg-cream-dark text-muted'
                  }`}
                >
                  <Icon className="h-5 w-5" aria-hidden="true" />
                </span>
                <span className="mt-2 text-xs font-bold text-charcoal">
                  {step.label}
                </span>
                {event?.changedAt && (
                  <span className="mt-0.5 text-[10px] font-medium text-muted">
                    {formatTimestamp(event.changedAt)}
                  </span>
                )}
              </li>
            )
          })}
        </ol>
      )}

      {/* Chronological Event History */}
      {timeline.length > 0 && (
        <div className="rounded-2xl border border-border-warm bg-cream/50 p-4">
          <h3 className="mb-3 flex items-center gap-1.5 text-xs font-bold uppercase tracking-wide text-muted">
            <Clock className="h-3.5 w-3.5" aria-hidden="true" />
            Status Timeline
          </h3>
          <ol className="space-y-3 border-l-2 border-border-warm pl-4">
            {timeline.map((ev, idx) => (
              <li key={`${ev.status}-${idx}`} className="relative">
                <span
                  className={`absolute top-1 -left-[21px] h-2.5 w-2.5 rounded-full ${
                    ev.status.toUpperCase() === 'CANCELLED'
                      ? 'bg-crimson'
                      : idx === timeline.length - 1
                        ? 'bg-orange-primary'
                        : 'bg-sage'
                  }`}
                  aria-hidden="true"
                />
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <span className="text-sm font-bold text-charcoal">
                    {formatStatusLabel(ev.status)}
                  </span>
                  <span className="text-xs font-medium text-muted">
                    {formatTimestamp(ev.changedAt)}
                  </span>
                </div>
                {ev.note && <p className="mt-0.5 text-xs text-muted">{ev.note}</p>}
              </li>
            ))}
          </ol>
        </div>
      )}
    </div>
  )
}
