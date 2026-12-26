import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { ArrowRight, X } from 'lucide-react'

const ANNOUNCEMENTS = [
  '✨ Meet Genie — your AI food assistant!',
  '🍕 Discover something delicious today.',
  '🥗 Smart food choices, powered by Genie.',
  '❤️ Delicious food. Smart choices.',
]

export function AnnouncementBar() {
  const [index, setIndex] = useState(0)
  const [dismissed, setDismissed] = useState(false)

  useEffect(() => {
    if (dismissed) return
    const id = window.setInterval(() => {
      setIndex((prev) => (prev + 1) % ANNOUNCEMENTS.length)
    }, 4500)
    return () => window.clearInterval(id)
  }, [dismissed])

  if (dismissed) return null

  return (
    <div className="relative shrink-0 overflow-hidden bg-gradient-to-r from-[#f26419] via-[#f78a22] to-[#f6ae2d] text-white">
      <div
        className="pointer-events-none absolute -top-6 left-12 h-16 w-40 rounded-full bg-white/12 blur-xl"
        aria-hidden="true"
      />
      <div
        className="pointer-events-none absolute -bottom-6 right-20 h-16 w-44 rounded-full bg-white/14 blur-xl"
        aria-hidden="true"
      />

      <div className="relative mx-auto flex max-w-7xl items-center justify-center gap-3 px-10 py-2 text-center text-xs font-semibold sm:text-[13px]">
        <span className="truncate drop-shadow-xs" key={index}>
          {ANNOUNCEMENTS[index]}
        </span>
        <Link
          to="/genie"
          className="inline-flex shrink-0 items-center gap-1 rounded-full bg-white px-3 py-1 text-[11px] font-bold text-charcoal shadow-xs transition hover:bg-cream hover:text-orange-primary"
        >
          Chat Now
          <ArrowRight className="h-3 w-3" aria-hidden="true" />
        </Link>

        <button
          type="button"
          onClick={() => setDismissed(true)}
          aria-label="Dismiss announcement"
          className="absolute top-1/2 right-3 -translate-y-1/2 rounded-full p-1 text-white/85 transition hover:bg-white/20 hover:text-white"
        >
          <X className="h-4 w-4" aria-hidden="true" />
        </button>
      </div>
    </div>
  )
}
