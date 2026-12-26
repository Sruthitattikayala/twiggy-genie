import { Link } from 'react-router-dom'
import { ArrowRight, Sparkles, UtensilsCrossed } from 'lucide-react'
import { useAuth } from '../context/AuthContext'

interface PlaceholderPageProps {
  title: string
  description: string
  phaseLabel: string
}

export function PlaceholderPage({
  title,
  description,
  phaseLabel,
}: PlaceholderPageProps) {
  const { isAuthenticated } = useAuth()

  return (
    <div className="mx-auto max-w-3xl px-4 py-12 sm:px-6">
      <div className="card-warm p-8 text-center sm:p-10">
        <span className="inline-flex items-center gap-1.5 rounded-full bg-orange-soft px-3 py-1 text-xs font-bold text-orange-primary">
          <Sparkles className="h-3.5 w-3.5" aria-hidden="true" />
          {phaseLabel}
        </span>
        <h1 className="font-display mt-4 text-3xl font-extrabold text-charcoal">
          {title}
        </h1>
        <p className="mx-auto mt-3 max-w-md text-sm leading-relaxed text-muted">
          {description}
        </p>

        <div className="mt-7 flex flex-wrap items-center justify-center gap-3">
          {isAuthenticated ? (
            <Link to="/profile" className="btn-primary text-sm">
              Manage Profile &amp; Preferences
              <ArrowRight className="h-4 w-4" aria-hidden="true" />
            </Link>
          ) : (
            <>
              <Link to="/register" className="btn-primary text-sm">
                <UtensilsCrossed className="h-4 w-4" aria-hidden="true" />
                Create Account
              </Link>
              <Link to="/login" className="btn-secondary text-sm">
                Sign In
              </Link>
            </>
          )}
        </div>
      </div>
    </div>
  )
}
