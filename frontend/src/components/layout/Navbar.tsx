import { Link, NavLink, useNavigate } from 'react-router-dom'
import {
  Home,
  UtensilsCrossed,
  Search,
  Sparkles,
  ShoppingCart,
  Package,
  User,
  LogOut,
  ChevronDown,
} from 'lucide-react'
import { useAuth } from '../../context/AuthContext'
import { useProfile } from '../../context/ProfileContext'
import { useCart } from '../../context/CartContext'
import { useCelebration } from '../../context/CelebrationContext'
import { getInitials } from '../../utils/format'

/**
 * Simple warm orange cloche logo mark matching the approved Twiggy Genie mockup.
 */
function ClocheLogo() {
  return (
    <svg
      width="34"
      height="26"
      viewBox="0 0 38 28"
      fill="none"
      xmlns="http://www.w3.org/2000/svg"
      aria-hidden="true"
      className="shrink-0"
    >
      <circle cx="19" cy="5.5" r="3" fill="#F26419" />
      <path d="M5 20 C5 11.5 11.5 7 19 7 C26.5 7 33 11.5 33 20 Z" fill="url(#clocheGrad)" />
      <rect x="2" y="21" width="34" height="4" rx="2" fill="#D9520E" />
      <path d="M11 16 C12 12 15 10.5 18 10" stroke="#FFE3B3" strokeWidth="2" strokeLinecap="round" />
      <defs>
        <linearGradient id="clocheGrad" x1="5" y1="7" x2="33" y2="20" gradientUnits="userSpaceOnUse">
          <stop stopColor="#FF8E3C" />
          <stop offset="1" stopColor="#F26419" />
        </linearGradient>
      </defs>
    </svg>
  )
}

export function Navbar() {
  const { isAuthenticated, user, logout } = useAuth()
  const { profile } = useProfile()
  const { itemCount } = useCart()
  const { cartBounceKey } = useCelebration()
  const navigate = useNavigate()

  const handleLogout = () => {
    logout()
    navigate('/login')
  }

  const navLinkClass = ({ isActive }: { isActive: boolean }) =>
    `relative inline-flex items-center gap-1.5 px-3 py-2 text-sm font-semibold transition-colors ${
      isActive
        ? 'text-orange-primary after:absolute after:right-2 after:bottom-0 after:left-2 after:h-[2.5px] after:rounded-full after:bg-orange-primary'
        : 'text-charcoal hover:text-orange-primary'
    }`

  return (
    <header className="sticky top-0 z-40 shrink-0 border-b border-border-warm/80 bg-white/95 shadow-[0_1px_12px_rgba(31,36,33,0.04)] backdrop-blur-md">
      <div className="mx-auto flex h-16 max-w-7xl items-center justify-between px-4 sm:px-6">
        {/* Brand Logo */}
        <Link to="/" className="flex items-center gap-2 focus-visible:outline-2">
          <ClocheLogo />
          <span className="font-display text-2xl font-extrabold tracking-tight text-charcoal">
            Twiggy{' '}
            <span className="font-display italic font-bold text-orange-primary">
              Genie
            </span>
          </span>
        </Link>

        {/* Center Desktop Nav */}
        <nav className="hidden items-center gap-2 md:flex" aria-label="Main navigation">
          <NavLink to="/" end className={navLinkClass}>
            <Home className="h-4 w-4" aria-hidden="true" />
            Home
          </NavLink>
          <NavLink to="/restaurants" className={navLinkClass}>
            <UtensilsCrossed className="h-4 w-4 md:hidden lg:inline" aria-hidden="true" />
            Restaurants
          </NavLink>
          <NavLink to="/foods" className={navLinkClass}>
            <Search className="h-4 w-4 md:hidden lg:inline" aria-hidden="true" />
            Search Foods
          </NavLink>
          {isAuthenticated && (
            <NavLink to="/orders" className={navLinkClass}>
              <Package className="h-4 w-4 md:hidden lg:inline" aria-hidden="true" />
              My Orders
            </NavLink>
          )}
          {isAuthenticated && (
            <NavLink to="/profile" className={navLinkClass}>
              <User className="h-4 w-4 md:hidden lg:inline" aria-hidden="true" />
              Profile
            </NavLink>
          )}
          <NavLink to="/genie" className={navLinkClass}>
            <Sparkles className="h-4 w-4 text-orange-primary" aria-hidden="true" />
            Genie AI
          </NavLink>
        </nav>

        {/* Right Actions */}
        <div className="flex items-center gap-3">
          {isAuthenticated ? (
            <>
              <Link
                to="/cart"
                className="relative inline-flex h-10 w-10 items-center justify-center rounded-full transition hover:bg-orange-soft"
                aria-label={`Shopping cart with ${itemCount} items`}
              >
                <span
                  key={cartBounceKey}
                  className={cartBounceKey > 0 ? 'animate-tg-cart-bounce inline-flex' : 'inline-flex'}
                >
                  <ShoppingCart className="h-5 w-5 text-charcoal" aria-hidden="true" />
                </span>
                {itemCount > 0 && (
                  <span className="absolute top-0.5 right-0 inline-flex h-4.5 min-w-4.5 items-center justify-center rounded-full bg-orange-primary px-1 text-[10px] font-bold text-white shadow-xs">
                    {itemCount}
                  </span>
                )}
              </Link>

              <Link
                to="/profile"
                className="inline-flex items-center gap-1 rounded-full p-0.5 transition hover:bg-cream"
                aria-label="Open profile and preferences"
              >
                <span className="flex h-9 w-9 items-center justify-center rounded-full bg-[#6d4c41] text-xs font-bold text-white shadow-xs">
                  {getInitials(profile?.fullName ?? user?.fullName)}
                </span>
                <ChevronDown className="hidden h-4 w-4 text-muted sm:inline" aria-hidden="true" />
              </Link>

              <button
                type="button"
                onClick={handleLogout}
                className="hidden items-center gap-1 rounded-full px-2.5 py-1.5 text-xs font-semibold text-muted transition hover:bg-crimson-soft hover:text-crimson sm:inline-flex"
                title="Sign out"
                aria-label="Sign out"
              >
                <LogOut className="h-4 w-4" aria-hidden="true" />
              </button>
            </>
          ) : (
            <div className="flex items-center gap-2">
              <Link
                to="/login"
                className="rounded-full px-4 py-2 text-sm font-semibold text-charcoal transition hover:bg-cream"
              >
                Sign In
              </Link>
              <Link to="/register" className="btn-primary rounded-full px-4 py-2 text-sm">
                Get Started
              </Link>
            </div>
          )}
        </div>
      </div>
    </header>
  )
}
