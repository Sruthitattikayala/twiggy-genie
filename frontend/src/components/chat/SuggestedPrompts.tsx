import { Sparkles } from 'lucide-react'
import { formatDietLabel } from '../../utils/format'

interface SuggestedPromptsProps {
  diet?: string | null
  city?: string | null
  budget?: number | null
  onSelect: (prompt: string) => void
}

export function SuggestedPrompts({
  diet,
  city,
  budget,
  onSelect,
}: SuggestedPromptsProps) {
  const cityLabel = city || 'Bengaluru'
  const dietLabel = diet ? formatDietLabel(diet) : 'vegetarian'
  const budgetLabel = budget != null ? `under ₹${budget}` : 'under ₹350'

  const prompts = [
    `Show top-rated open restaurants in ${cityLabel}`,
    `Find a safe ${dietLabel} meal ${budgetLabel}`,
    'What is currently in my cart?',
    'Preview my order before placing it',
  ]

  return (
    <div className="flex flex-wrap gap-2">
      {prompts.map((prompt) => (
        <button
          key={prompt}
          type="button"
          onClick={() => onSelect(prompt)}
          className="inline-flex items-center gap-1.5 rounded-full border border-border-warm bg-surface px-3.5 py-2 text-xs font-semibold text-charcoal transition hover:border-orange-primary/50 hover:bg-orange-soft"
        >
          <Sparkles className="h-3.5 w-3.5 text-orange-primary" aria-hidden="true" />
          {prompt}
        </button>
      ))}
    </div>
  )
}
