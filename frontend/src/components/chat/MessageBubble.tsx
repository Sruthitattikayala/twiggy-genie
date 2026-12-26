import ReactMarkdown from 'react-markdown'
import {
  AlertTriangle,
  Bot,
  ShieldCheck,
  User as UserIcon,
} from 'lucide-react'
import type { ToolTraceEntry } from '../../types/api'
import { ToolTraceAccordion } from './ToolTraceAccordion'

interface MessageBubbleProps {
  role: 'USER' | 'ASSISTANT' | 'SYSTEM' | string
  content: string
  toolTrace?: ToolTraceEntry[]
  promptInjectionDetected?: boolean
  degraded?: boolean
  createdAt?: string
}

export function MessageBubble({
  role,
  content,
  toolTrace,
  promptInjectionDetected,
  degraded,
  createdAt,
}: MessageBubbleProps) {
  const isUser = role.toUpperCase() === 'USER'

  return (
    <div className={`flex items-start gap-2.5 ${isUser ? 'justify-end' : 'justify-start'}`}>
      {!isUser && (
        <span
          className="mt-0.5 flex h-8 w-8 shrink-0 items-center justify-center rounded-xl bg-gradient-to-br from-orange-primary to-amber-accent text-white shadow-xs"
          aria-hidden="true"
        >
          <Bot className="h-4.5 w-4.5" />
        </span>
      )}

      <div
        className={`max-w-[88%] rounded-2xl px-4 py-3 text-sm leading-relaxed sm:max-w-[78%] ${
          isUser
            ? 'rounded-tr-sm bg-charcoal text-cream shadow-xs'
            : 'rounded-tl-sm border border-border-warm bg-surface text-charcoal shadow-xs'
        }`}
      >
        {!isUser && promptInjectionDetected && (
          <div className="mb-2 inline-flex items-center gap-1.5 rounded-full border border-green-200 bg-sage-soft px-2.5 py-0.5 text-[11px] font-bold text-sage">
            <ShieldCheck className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
            Prompt injection detected &amp; neutralized
          </div>
        )}

        {!isUser && degraded && (
          <div className="mb-2 flex items-center gap-1.5 rounded-xl border border-amber-200 bg-amber-soft px-3 py-1.5 text-xs font-semibold text-amber-900">
            <AlertTriangle className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
            AI degraded mode — browsing, cart, and checkout remain fully available.
          </div>
        )}

        {isUser ? (
          <p className="whitespace-pre-wrap">{content}</p>
        ) : (
          <div className="space-y-2 [&_li]:ml-4 [&_ol]:list-decimal [&_ol]:space-y-1 [&_p]:leading-relaxed [&_strong]:font-bold [&_strong]:text-charcoal [&_ul]:list-disc [&_ul]:space-y-1">
            <ReactMarkdown>{content}</ReactMarkdown>
          </div>
        )}

        {!isUser && toolTrace && toolTrace.length > 0 && (
          <ToolTraceAccordion traces={toolTrace} />
        )}

        {createdAt && (
          <p
            className={`mt-1.5 text-[10px] font-medium ${
              isUser ? 'text-cream/60' : 'text-muted'
            }`}
          >
            {new Date(createdAt).toLocaleTimeString('en-IN', {
              hour: '2-digit',
              minute: '2-digit',
            })}
          </p>
        )}
      </div>

      {isUser && (
        <span
          className="mt-0.5 flex h-8 w-8 shrink-0 items-center justify-center rounded-xl bg-cream-dark text-charcoal"
          aria-hidden="true"
        >
          <UserIcon className="h-4 w-4" />
        </span>
      )}
    </div>
  )
}
