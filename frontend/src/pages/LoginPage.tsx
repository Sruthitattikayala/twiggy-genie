import { useState, type FormEvent } from 'react'
import { Link, useLocation, useNavigate } from 'react-router-dom'
import {
  Eye,
  EyeOff,
  Flame,
  ShieldCheck,
  Sparkles,
  UtensilsCrossed,
  AlertCircle,
  CheckCircle2,
  Loader2,
} from 'lucide-react'
import { useAuth } from '../context/AuthContext'
import { parseApiError } from '../api/client'

interface LocationState {
  from?: string
  registeredEmail?: string
}

export function LoginPage() {
  const { login, sessionNotice, clearSessionNotice } = useAuth()
  const navigate = useNavigate()
  const location = useLocation()
  const state = (location.state as LocationState | null) ?? null

  const [email, setEmail] = useState(state?.registeredEmail ?? '')
  const [password, setPassword] = useState('')
  const [showPassword, setShowPassword] = useState(false)
  const [submitting, setSubmitting] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({})

  const validate = (): boolean => {
    const errs: Record<string, string> = {}
    const trimmed = email.trim()
    if (!trimmed) {
      errs.email = 'Please enter your email address.'
    } else if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(trimmed)) {
      errs.email = 'Please enter a valid email address.'
    }
    if (!password) {
      errs.password = 'Please enter your password.'
    }
    setFieldErrors(errs)
    return Object.keys(errs).length === 0
  }

  const handleSubmit = async (e: FormEvent) => {
    e.preventDefault()
    setError(null)
    clearSessionNotice()
    if (!validate()) return

    setSubmitting(true)
    try {
      await login({ email: email.trim(), password })
      const redirectTo =
        state?.from && state.from !== '/login' ? state.from : '/profile'
      navigate(redirectTo, { replace: true })
    } catch (err) {
      const parsed = parseApiError(err)
      setError(parsed.message)
      if (parsed.fieldErrors) setFieldErrors(parsed.fieldErrors)
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <div className="mx-auto grid min-h-[calc(100vh-4rem)] max-w-6xl items-center gap-8 px-4 py-8 sm:px-6 lg:grid-cols-2 lg:gap-12">
      {/* Left Brand Showcase */}
      <div className="relative hidden overflow-hidden rounded-3xl bg-charcoal p-10 text-cream shadow-xl lg:flex lg:min-h-[540px] lg:flex-col lg:justify-between">
        <div
          className="pointer-events-none absolute -top-24 -right-24 h-72 w-72 rounded-full bg-orange-primary/30 blur-3xl"
          aria-hidden="true"
        />
        <div
          className="pointer-events-none absolute -bottom-24 -left-24 h-72 w-72 rounded-full bg-amber-accent/20 blur-3xl"
          aria-hidden="true"
        />

        <div className="relative">
          <div className="inline-flex items-center gap-2 rounded-full bg-white/10 px-3.5 py-1.5 text-xs font-semibold text-amber-accent">
            <ShieldCheck className="h-4 w-4" aria-hidden="true" />
            Smart Food Safety Guardian
          </div>
          <h1 className="font-display mt-6 text-4xl leading-tight font-extrabold tracking-tight">
            Order smarter, safer, and faster with{' '}
            <span className="text-orange-primary">Twiggy Genie</span>.
          </h1>
          <p className="mt-4 max-w-md text-base leading-relaxed text-cream/75">
            Every recommendation, cart check, and order confirmation respects your
            diet, allergens, and budget—enforced directly by our backend.
          </p>
        </div>

        <div className="relative space-y-3.5 pt-8">
          <div className="flex items-start gap-3 rounded-2xl bg-white/8 p-4 backdrop-blur-xs">
            <span className="flex h-9 w-9 shrink-0 items-center justify-center rounded-xl bg-orange-primary/20 text-orange-primary">
              <UtensilsCrossed className="h-4.5 w-4.5" aria-hidden="true" />
            </span>
            <div>
              <p className="text-sm font-bold text-cream">120 Restaurants &amp; 3,000 Dishes</p>
              <p className="text-xs text-cream/70">
                Live catalog across 6 cities with dynamic Haversine ETA.
              </p>
            </div>
          </div>
          <div className="flex items-start gap-3 rounded-2xl bg-white/8 p-4 backdrop-blur-xs">
            <span className="flex h-9 w-9 shrink-0 items-center justify-center rounded-xl bg-amber-accent/20 text-amber-accent">
              <Sparkles className="h-4.5 w-4.5" aria-hidden="true" />
            </span>
            <div>
              <p className="text-sm font-bold text-cream">Diet, Allergen &amp; ₹2,000 Budget Guard</p>
              <p className="text-xs text-cream/70">
                Supports Veg, Jain, Eggetarian &amp; Non-Veg with explicit checkout confirmation.
              </p>
            </div>
          </div>
        </div>
      </div>

      {/* Right Login Card */}
      <div className="card-warm mx-auto w-full max-w-md p-6 sm:p-8">
        <div className="mb-6 flex items-center gap-3">
          <span className="flex h-11 w-11 items-center justify-center rounded-2xl bg-gradient-to-br from-orange-primary to-amber-accent text-white shadow-sm lg:hidden">
            <Flame className="h-5 w-5" aria-hidden="true" />
          </span>
          <div>
            <h2 className="font-display text-2xl font-extrabold text-charcoal">
              Welcome back
            </h2>
            <p className="text-sm text-muted">
              Sign in to access your profile, safe cart, and orders.
            </p>
          </div>
        </div>

        {state?.registeredEmail && !error && (
          <div
            role="status"
            className="mb-5 flex items-start gap-2.5 rounded-xl border border-green-200 bg-sage-soft px-3.5 py-3 text-sm text-sage"
          >
            <CheckCircle2 className="mt-0.5 h-4 w-4 shrink-0" aria-hidden="true" />
            <span>Account created successfully! Please sign in to continue.</span>
          </div>
        )}

        {sessionNotice && !error && (
          <div
            role="status"
            className="mb-5 flex items-start gap-2.5 rounded-xl border border-amber-200 bg-amber-soft px-3.5 py-3 text-sm text-amber-900"
          >
            <AlertCircle className="mt-0.5 h-4 w-4 shrink-0" aria-hidden="true" />
            <span>{sessionNotice}</span>
          </div>
        )}

        {error && (
          <div
            role="alert"
            className="mb-5 flex items-start gap-2.5 rounded-xl border border-red-200 bg-crimson-soft px-3.5 py-3 text-sm text-crimson"
          >
            <AlertCircle className="mt-0.5 h-4 w-4 shrink-0" aria-hidden="true" />
            <span>{error}</span>
          </div>
        )}

        <form onSubmit={handleSubmit} noValidate className="space-y-4">
          <div>
            <label
              htmlFor="login-email"
              className="mb-1.5 block text-sm font-semibold text-charcoal"
            >
              Email address
            </label>
            <input
              id="login-email"
              type="email"
              autoComplete="email"
              placeholder="you@example.com"
              value={email}
              onChange={(e) => {
                setEmail(e.target.value)
                if (fieldErrors.email) {
                  setFieldErrors((prev) => ({ ...prev, email: '' }))
                }
              }}
              className={`input-warm ${fieldErrors.email ? 'border-crimson' : ''}`}
              aria-invalid={Boolean(fieldErrors.email)}
              aria-describedby={fieldErrors.email ? 'login-email-err' : undefined}
            />
            {fieldErrors.email && (
              <p id="login-email-err" className="mt-1 text-xs font-medium text-crimson">
                {fieldErrors.email}
              </p>
            )}
          </div>

          <div>
            <label
              htmlFor="login-password"
              className="mb-1.5 block text-sm font-semibold text-charcoal"
            >
              Password
            </label>
            <div className="relative">
              <input
                id="login-password"
                type={showPassword ? 'text' : 'password'}
                autoComplete="current-password"
                placeholder="Enter your password"
                value={password}
                onChange={(e) => {
                  setPassword(e.target.value)
                  if (fieldErrors.password) {
                    setFieldErrors((prev) => ({ ...prev, password: '' }))
                  }
                }}
                className={`input-warm pr-11 ${fieldErrors.password ? 'border-crimson' : ''}`}
                aria-invalid={Boolean(fieldErrors.password)}
                aria-describedby={fieldErrors.password ? 'login-password-err' : undefined}
              />
              <button
                type="button"
                onClick={() => setShowPassword((prev) => !prev)}
                className="absolute top-1/2 right-2.5 -translate-y-1/2 rounded-lg p-1.5 text-muted transition hover:bg-cream-dark hover:text-charcoal"
                aria-label={showPassword ? 'Hide password' : 'Show password'}
              >
                {showPassword ? (
                  <EyeOff className="h-4.5 w-4.5" aria-hidden="true" />
                ) : (
                  <Eye className="h-4.5 w-4.5" aria-hidden="true" />
                )}
              </button>
            </div>
            {fieldErrors.password && (
              <p id="login-password-err" className="mt-1 text-xs font-medium text-crimson">
                {fieldErrors.password}
              </p>
            )}
          </div>

          <button
            type="submit"
            disabled={submitting}
            className="btn-primary mt-2 w-full py-3 text-sm"
          >
            {submitting ? (
              <>
                <Loader2 className="h-4 w-4 animate-spin" aria-hidden="true" />
                Signing in...
              </>
            ) : (
              'Sign In'
            )}
          </button>
        </form>

        <p className="mt-6 text-center text-sm text-muted">
          New to Twiggy Genie?{' '}
          <Link
            to="/register"
            className="font-bold text-orange-primary underline-offset-4 hover:underline"
          >
            Create an account
          </Link>
        </p>
      </div>
    </div>
  )
}
