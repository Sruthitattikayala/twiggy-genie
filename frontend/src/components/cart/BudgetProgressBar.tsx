import { AlertTriangle, CheckCircle2, ShieldAlert } from 'lucide-react'
import { formatINR } from '../../utils/format'
import { PiggyBankIllustration } from '../illustrations/PiggyBankIllustration'

const HIGH_VALUE_THRESHOLD = 2000

interface BudgetProgressBarProps {
  totalAmount: number
  userBudget: number | null
  withinUserBudget: boolean | null
  requiresHighValueConfirmation: boolean
  threshold?: number
  message?: string
}

export function BudgetProgressBar({
  totalAmount,
  userBudget,
  withinUserBudget,
  requiresHighValueConfirmation,
  threshold = HIGH_VALUE_THRESHOLD,
  message,
}: BudgetProgressBarProps) {
  const hasUserBudget = userBudget != null && userBudget > 0
  const percent = hasUserBudget
    ? Math.min(100, Math.round((totalAmount / userBudget) * 100))
    : Math.min(100, Math.round((totalAmount / threshold) * 100))

  const barColor = requiresHighValueConfirmation
    ? 'bg-crimson'
    : withinUserBudget === false
      ? 'bg-amber-500'
      : 'bg-sage'

  const remaining = hasUserBudget ? userBudget - totalAmount : null

  return (
    <div className="rounded-2xl border border-border-warm bg-gradient-to-br from-cream to-amber-soft/50 p-4">
      <div className="flex items-center gap-3">
        <PiggyBankIllustration size={62} className="shrink-0" />
        <div className="min-w-0 flex-1">
          <div className="flex flex-wrap items-center justify-between gap-2 text-xs font-bold">
            <span className="font-display text-sm font-extrabold text-charcoal">
              Your Budget Progress
            </span>
            <span className="text-muted">
              {hasUserBudget
                ? `${formatINR(totalAmount)} / ${formatINR(userBudget)}`
                : `${formatINR(totalAmount)} / ${formatINR(threshold)}`}
            </span>
          </div>

          <div className="mt-2 h-2.5 w-full overflow-hidden rounded-full bg-cream-dark">
            <div
              className={`h-full rounded-full transition-all duration-300 ${barColor}`}
              style={{ width: `${percent}%` }}
              role="progressbar"
              aria-valuenow={percent}
              aria-valuemin={0}
              aria-valuemax={100}
            />
          </div>
        </div>
      </div>

      <div className="mt-2.5 space-y-1.5 text-xs">
        {requiresHighValueConfirmation && (
          <p className="flex items-start gap-1.5 font-semibold text-crimson">
            <ShieldAlert className="mt-0.5 h-4 w-4 shrink-0" aria-hidden="true" />
            <span>
              High-value order: total exceeds {formatINR(threshold)}. Additional
              explicit confirmation is required at checkout.
            </span>
          </p>
        )}

        {hasUserBudget && withinUserBudget === false && remaining != null && (
          <p className="flex items-start gap-1.5 font-semibold text-amber-900">
            <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0 text-amber-600" aria-hidden="true" />
            <span>
              Over your saved budget by {formatINR(Math.abs(remaining))}.
            </span>
          </p>
        )}

        {hasUserBudget && withinUserBudget !== false && !requiresHighValueConfirmation && remaining != null && (
          <p className="flex items-start gap-1.5 font-semibold text-sage">
            <CheckCircle2 className="mt-0.5 h-4 w-4 shrink-0" aria-hidden="true" />
            <span>{formatINR(remaining)} remaining in your saved budget.</span>
          </p>
        )}

        {!hasUserBudget && !requiresHighValueConfirmation && (
          <p className="text-muted">
            {message || `No personal budget set. Extra confirmation applies above ${formatINR(threshold)}.`}
          </p>
        )}
      </div>
    </div>
  )
}
