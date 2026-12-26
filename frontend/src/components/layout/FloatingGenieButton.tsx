import { Link, useLocation } from 'react-router-dom'
import { MessageCircle } from 'lucide-react'
import { BurgerGenieMascot } from '../illustrations/BurgerGenieMascot'

/**
 * Floating Genie mascot & orange chat button matching the approved mockup.
 * Hidden on /genie, /login, and /register.
 */
export function FloatingGenieButton() {
  const { pathname } = useLocation()

  if (pathname === '/genie' || pathname === '/login' || pathname === '/register') {
    return null
  }

  return (
    <Link
      to="/genie"
      aria-label="Need help? Ask Genie anything!"
      className="group fixed right-4 bottom-20 z-30 flex flex-col items-end gap-1.5 md:right-6 md:bottom-6"
    >
      <div className="flex items-center gap-2">
        <div className="hidden rounded-2xl rounded-br-xs border border-border-warm bg-white px-3.5 py-2 text-right shadow-lg transition group-hover:border-orange-primary/40 sm:block">
          <p className="font-display text-xs font-extrabold text-charcoal">Need help?</p>
          <p className="text-[11px] font-medium text-muted">Ask Genie anything!</p>
        </div>
        <span className="animate-tg-float flex h-14 w-14 items-center justify-center rounded-full border-2 border-amber-200 bg-white shadow-lg transition group-hover:scale-105">
          <BurgerGenieMascot mood="happy" size={48} />
        </span>
      </div>

      <span className="flex h-12 w-12 items-center justify-center rounded-full bg-gradient-to-br from-orange-primary to-amber-accent text-white shadow-xl transition group-hover:scale-105">
        <MessageCircle className="h-6 w-6 fill-white/20" aria-hidden="true" />
      </span>
    </Link>
  )
}
