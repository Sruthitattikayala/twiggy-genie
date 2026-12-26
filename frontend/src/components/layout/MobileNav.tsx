import { NavLink } from 'react-router-dom'
import { Home, UtensilsCrossed, Sparkles, ShoppingBag, User } from 'lucide-react'
import { useAuth } from '../../context/AuthContext'
import { useCart } from '../../context/CartContext'

export function MobileNav() {
  const { isAuthenticated } = useAuth()
  const { itemCount } = useCart()

  const linkClass = ({ isActive }: { isActive: boolean }) =>
    `relative flex flex-1 flex-col items-center justify-center gap-1 py-2 text-[11px] font-semibold transition-colors ${
      isActive ? 'text-orange-primary' : 'text-muted hover:text-charcoal'
    }`

  return (
    <nav
      className="fixed right-0 bottom-0 left-0 z-40 border-t border-border-warm bg-surface/95 backdrop-blur-md md:hidden"
      aria-label="Mobile navigation"
    >
      <div className="mx-auto flex max-w-lg items-center justify-around px-1 pb-[env(safe-area-inset-bottom)]">
        <NavLink to="/" end className={linkClass}>
          <Home className="h-5 w-5" aria-hidden="true" />
          <span>Home</span>
        </NavLink>
        <NavLink to="/restaurants" className={linkClass}>
          <UtensilsCrossed className="h-5 w-5" aria-hidden="true" />
          <span>Browse</span>
        </NavLink>
        <NavLink to="/genie" className={linkClass}>
          <Sparkles className="h-5 w-5" aria-hidden="true" />
          <span>Genie</span>
        </NavLink>
        <NavLink to={isAuthenticated ? '/cart' : '/login'} className={linkClass}>
          <span className="relative">
            <ShoppingBag className="h-5 w-5" aria-hidden="true" />
            {isAuthenticated && itemCount > 0 && (
              <span className="absolute -top-1.5 -right-2 inline-flex h-4 min-w-4 items-center justify-center rounded-full bg-orange-primary px-1 text-[10px] font-bold text-white">
                {itemCount}
              </span>
            )}
          </span>
          <span>Cart</span>
        </NavLink>
        <NavLink to={isAuthenticated ? '/profile' : '/login'} className={linkClass}>
          <User className="h-5 w-5" aria-hidden="true" />
          <span>{isAuthenticated ? 'Profile' : 'Login'}</span>
        </NavLink>
      </div>
    </nav>
  )
}
