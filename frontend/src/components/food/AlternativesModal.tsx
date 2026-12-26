import { useEffect, useState } from 'react'
import {
  AlertTriangle,
  Clock,
  Loader2,
  Plus,
  ShieldCheck,
  Sparkles,
  Star,
  X,
} from 'lucide-react'
import { safeguardApi } from '../../api/safeguardApi'
import { parseApiError } from '../../api/client'
import type { AlternativeSuggestion } from '../../types/api'
import { formatINR } from '../../utils/format'
import { DietBadge } from '../common/DietBadge'
import { AllergenTags } from '../common/AllergenTags'

interface AlternativesModalProps {
  open: boolean
  dishId: string | null
  dishName: string | null
  conflictMessage: string | null
  onClose: () => void
  onSelectAlternative: (alternative: AlternativeSuggestion) => Promise<void>
}

export function AlternativesModal({
  open,
  dishId,
  dishName,
  conflictMessage,
  onClose,
  onSelectAlternative,
}: AlternativesModalProps) {
  const [alternatives, setAlternatives] = useState<AlternativeSuggestion[]>([])
  const [loading, setLoading] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [addingId, setAddingId] = useState<string | null>(null)

  useEffect(() => {
    if (!open || !dishId) return
    let cancelled = false
    setLoading(true)
    setError(null)
    setAlternatives([])

    safeguardApi
      .getAlternatives(dishId, 5)
      .then((list) => {
        if (!cancelled) setAlternatives(list)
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
  }, [open, dishId])

  if (!open) return null

  const handleAdd = async (alt: AlternativeSuggestion) => {
    setAddingId(alt.dishId)
    setError(null)
    try {
      await onSelectAlternative(alt)
      onClose()
    } catch (err) {
      setError(parseApiError(err).message)
    } finally {
      setAddingId(null)
    }
  }

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center bg-charcoal/55 p-4 backdrop-blur-xs"
      role="dialog"
      aria-modal="true"
      aria-labelledby="alt-modal-title"
      onClick={onClose}
    >
      <div
        className="card-warm flex max-h-[88vh] w-full max-w-2xl flex-col overflow-hidden bg-surface"
        onClick={(e) => e.stopPropagation()}
      >
        {/* Header */}
        <div className="flex items-start justify-between gap-4 border-b border-border-warm bg-cream px-5 py-4 sm:px-6">
          <div>
            <div className="inline-flex items-center gap-1.5 rounded-full bg-crimson-soft px-2.5 py-0.5 text-xs font-bold text-crimson">
              <AlertTriangle className="h-3.5 w-3.5" aria-hidden="true" />
              Food Safety Guardian
            </div>
            <h2
              id="alt-modal-title"
              className="font-display mt-2 text-xl font-extrabold text-charcoal"
            >
              Safe alternatives{dishName ? ` for ${dishName}` : ''}
            </h2>
            {conflictMessage && (
              <p className="mt-1 text-sm text-crimson">{conflictMessage}</p>
            )}
          </div>
          <button
            type="button"
            onClick={onClose}
            className="rounded-xl p-2 text-muted transition hover:bg-cream-dark hover:text-charcoal"
            aria-label="Close alternatives dialog"
          >
            <X className="h-5 w-5" aria-hidden="true" />
          </button>
        </div>

        {/* Body */}
        <div className="flex-1 overflow-y-auto p-5 sm:p-6">
          {loading && (
            <div className="flex flex-col items-center justify-center gap-2 py-10 text-muted">
              <Loader2 className="h-6 w-6 animate-spin text-orange-primary" aria-hidden="true" />
              <p className="text-sm font-medium">
                Finding safe diet &amp; allergen-compatible alternatives...
              </p>
            </div>
          )}

          {error && (
            <div
              role="alert"
              className="mb-4 rounded-xl border border-red-200 bg-crimson-soft px-4 py-3 text-sm text-crimson"
            >
              {error}
            </div>
          )}

          {!loading && !error && alternatives.length === 0 && (
            <div className="rounded-2xl border border-border-warm bg-cream p-6 text-center">
              <Sparkles className="mx-auto h-7 w-7 text-orange-primary" aria-hidden="true" />
              <h3 className="font-display mt-2 text-base font-bold text-charcoal">
                No matching safe alternatives found
              </h3>
              <p className="mt-1 text-sm text-muted">
                No open restaurant dishes matched all your current diet, allergen,
                and budget restrictions simultaneously. Try browsing another cuisine
                or updating your preferences in Profile.
              </p>
            </div>
          )}

          {!loading && alternatives.length > 0 && (
            <div className="space-y-3">
              {alternatives.map((alt) => (
                <div
                  key={alt.dishId}
                  className="flex flex-col justify-between gap-3 rounded-2xl border border-border-warm bg-cream/50 p-4 sm:flex-row sm:items-center"
                >
                  <div className="min-w-0 flex-1">
                    <div className="flex flex-wrap items-center gap-2">
                      <DietBadge diet={alt.jainFriendly ? 'jain' : alt.dietType} />
                      <span className="text-xs font-semibold text-orange-primary">
                        {alt.restaurantName}
                      </span>
                    </div>
                    <h3 className="font-display mt-1.5 text-base font-bold text-charcoal">
                      {alt.dishName}
                    </h3>
                    <p className="mt-1 flex items-center gap-1.5 text-xs font-medium text-sage">
                      <ShieldCheck className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
                      {alt.reason}
                    </p>
                    <div className="mt-2 flex flex-wrap items-center gap-3 text-xs text-muted">
                      {alt.rating != null && (
                        <span className="inline-flex items-center gap-1 font-semibold text-charcoal-light">
                          <Star className="h-3.5 w-3.5 fill-amber-accent text-amber-accent" aria-hidden="true" />
                          {alt.rating.toFixed(1)}
                        </span>
                      )}
                      <span className="inline-flex items-center gap-1">
                        <Clock className="h-3.5 w-3.5" aria-hidden="true" />
                        ~{alt.estimatedMinutes} min
                      </span>
                    </div>
                    <div className="mt-2">
                      <AllergenTags
                        allergens={alt.allergens}
                        ingredientsVerified={alt.ingredientsVerified}
                        compact
                      />
                    </div>
                  </div>

                  <div className="flex items-center justify-between gap-3 sm:flex-col sm:items-end">
                    <span className="font-display text-lg font-extrabold text-charcoal">
                      {formatINR(alt.price)}
                    </span>
                    <button
                      type="button"
                      disabled={addingId === alt.dishId}
                      onClick={() => void handleAdd(alt)}
                      className="btn-primary px-3.5 py-2 text-xs"
                    >
                      {addingId === alt.dishId ? (
                        <>
                          <Loader2 className="h-3.5 w-3.5 animate-spin" aria-hidden="true" />
                          Adding...
                        </>
                      ) : (
                        <>
                          <Plus className="h-3.5 w-3.5" aria-hidden="true" />
                          Add Safe Dish
                        </>
                      )}
                    </button>
                  </div>
                </div>
              ))}
            </div>
          )}
        </div>

        {/* Footer */}
        <div className="flex items-center justify-end border-t border-border-warm bg-surface px-5 py-3 sm:px-6">
          <button type="button" onClick={onClose} className="btn-secondary text-sm">
            Close
          </button>
        </div>
      </div>
    </div>
  )
}
