import { useState } from 'react'
import {
  Activity,
  AlertTriangle,
  CheckCircle2,
  ChevronDown,
  ChevronUp,
  Clock,
  ShieldAlert,
} from 'lucide-react'
import type { ToolTraceEntry } from '../../types/api'

interface ToolTraceAccordionProps {
  traces: ToolTraceEntry[]
}

function getOutcomeMeta(outcome: string) {
  switch (outcome.toUpperCase()) {
    case 'OK':
      return {
        label: 'OK',
        badge: 'bg-sage-soft text-sage border-green-200',
        Icon: CheckCircle2,
      }
    case 'BLOCKED':
      return {
        label: 'Blocked',
        badge: 'bg-crimson-soft text-crimson border-red-200',
        Icon: ShieldAlert,
      }
    case 'NEEDS_CONFIRMATION':
      return {
        label: 'Needs Confirm',
        badge: 'bg-amber-soft text-amber-900 border-amber-200',
        Icon: AlertTriangle,
      }
    default:
      return {
        label: outcome,
        badge: 'bg-crimson-soft text-crimson border-red-200',
        Icon: AlertTriangle,
      }
  }
}

export function ToolTraceAccordion({ traces }: ToolTraceAccordionProps) {
  const [expanded, setExpanded] = useState(false)

  if (!traces || traces.length === 0) return null

  const totalMs = traces.reduce((sum, t) => sum + (t.durationMs || 0), 0)
  const hasBlocked = traces.some((t) => t.outcome.toUpperCase() === 'BLOCKED')

  return (
    <div className="mt-2.5 overflow-hidden rounded-xl border border-border-warm bg-cream/70">
      <button
        type="button"
        onClick={() => setExpanded((prev) => !prev)}
        aria-expanded={expanded}
        className="flex w-full items-center justify-between gap-2 px-3 py-2 text-left text-xs font-semibold text-charcoal-light transition hover:bg-cream-dark"
      >
        <span className="inline-flex items-center gap-1.5">
          <Activity
            className={`h-3.5 w-3.5 ${hasBlocked ? 'text-crimson' : 'text-orange-primary'}`}
            aria-hidden="true"
          />
          MCP Tool Trace ({traces.length} {traces.length === 1 ? 'call' : 'calls'})
          <span className="text-[11px] font-medium text-muted">· {totalMs} ms</span>
        </span>
        {expanded ? (
          <ChevronUp className="h-3.5 w-3.5 text-muted" aria-hidden="true" />
        ) : (
          <ChevronDown className="h-3.5 w-3.5 text-muted" aria-hidden="true" />
        )}
      </button>

      {expanded && (
        <ol className="divide-y divide-border-warm/80 border-t border-border-warm bg-surface px-3 py-1">
          {traces.map((trace, idx) => {
            const meta = getOutcomeMeta(trace.outcome)
            const Icon = meta.Icon
            return (
              <li key={`${trace.toolName}-${idx}`} className="py-2.5 text-xs">
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <code className="rounded bg-cream-dark px-1.5 py-0.5 font-mono text-[11px] font-bold text-charcoal">
                    {trace.toolName}
                  </code>
                  <div className="flex items-center gap-2">
                    <span className="inline-flex items-center gap-0.5 text-[11px] text-muted">
                      <Clock className="h-3 w-3" aria-hidden="true" />
                      {trace.durationMs} ms
                    </span>
                    <span
                      className={`inline-flex items-center gap-1 rounded-full border px-2 py-0.5 text-[10px] font-bold ${meta.badge}`}
                    >
                      <Icon className="h-3 w-3" aria-hidden="true" />
                      {meta.label}
                    </span>
                  </div>
                </div>

                {trace.summary && (
                  <p className="mt-1 text-[11px] leading-relaxed text-charcoal-light">
                    {trace.summary}
                  </p>
                )}
                {trace.arguments && trace.arguments !== '{}' && (
                  <p className="mt-1 break-all font-mono text-[10px] text-muted">
                    args: {trace.arguments}
                  </p>
                )}
              </li>
            )
          })}
        </ol>
      )}
    </div>
  )
}
