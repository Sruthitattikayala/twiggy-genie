import { useEffect, useState, type FormEvent } from 'react'
import { useNavigate } from 'react-router-dom'
import {
  MapPin,
  ShieldAlert,
  Wallet,
  CheckCircle2,
  AlertCircle,
  Loader2,
  LogOut,
  Save,
  User as UserIcon,
} from 'lucide-react'
import { catalogApi } from '../api/catalogApi'
import { parseApiError } from '../api/client'
import { DietBadge } from '../components/common/DietBadge'
import { LoadingSpinner } from '../components/common/LoadingSpinner'
import { useAuth } from '../context/AuthContext'
import { useProfile } from '../context/ProfileContext'
import {
  ALLERGEN_OPTIONS,
  DIET_OPTIONS,
  type DietType,
  type UpdateProfileRequest,
} from '../types/api'
import { formatINR, getInitials } from '../utils/format'

export function ProfilePage() {
  const { logout } = useAuth()
  const { profile, isLoading, error: loadError, updateProfile, refreshProfile } = useProfile()
  const navigate = useNavigate()

  const [cities, setCities] = useState<string[]>([])
  const [fullName, setFullName] = useState('')
  const [deliveryAddress, setDeliveryAddress] = useState('')
  const [city, setCity] = useState('')
  const [diet, setDiet] = useState<DietType>('veg')
  const [allergens, setAllergens] = useState<string[]>([])
  const [defaultBudget, setDefaultBudget] = useState('')

  const [saving, setSaving] = useState(false)
  const [saveSuccess, setSaveSuccess] = useState<string | null>(null)
  const [saveError, setSaveError] = useState<string | null>(null)
  const [budgetError, setBudgetError] = useState<string | null>(null)

  useEffect(() => {
    catalogApi
      .getCities()
      .then((list) => setCities(list))
      .catch(() => setCities([]))
  }, [])

  useEffect(() => {
    if (!profile) return
    setFullName(profile.fullName ?? '')
    setDeliveryAddress(profile.deliveryAddress ?? '')
    setCity(profile.city ?? '')
    setDiet(profile.diet ?? 'veg')
    setAllergens(profile.allergens ?? [])
    setDefaultBudget(
      profile.defaultBudget != null ? String(profile.defaultBudget) : '',
    )
  }, [profile])

  const toggleAllergen = (value: string) => {
    setAllergens((prev) =>
      prev.includes(value) ? prev.filter((a) => a !== value) : [...prev, value],
    )
  }

  const handleSubmit = async (e: FormEvent) => {
    e.preventDefault()
    setSaveError(null)
    setSaveSuccess(null)
    setBudgetError(null)

    const trimmedName = fullName.trim()
    if (trimmedName.length < 2) {
      setSaveError('Full name must be at least 2 characters.')
      return
    }

    const payload: UpdateProfileRequest = {
      fullName: trimmedName,
      deliveryAddress: deliveryAddress.trim(),
      city: city.trim(),
      diet,
      allergens,
    }

    if (defaultBudget.trim() !== '') {
      const parsed = Number(defaultBudget)
      if (Number.isNaN(parsed) || parsed <= 0) {
        setBudgetError('Please enter a valid positive budget amount in ₹.')
        return
      }
      payload.defaultBudget = parsed
    }

    setSaving(true)
    try {
      await updateProfile(payload)
      setSaveSuccess('Your profile and food safety preferences have been saved.')
    } catch (err) {
      setSaveError(parseApiError(err).message)
    } finally {
      setSaving(false)
    }
  }

  const handleLogout = () => {
    logout()
    navigate('/login')
  }

  if (isLoading && !profile) {
    return <LoadingSpinner label="Loading your profile and safety preferences..." />
  }

  return (
    <div className="mx-auto max-w-4xl px-4 py-8 sm:px-6">
      {/* Header Summary Card */}
      <div className="card-warm mb-6 flex flex-col justify-between gap-4 p-6 sm:flex-row sm:items-center">
        <div className="flex items-center gap-4">
          <div className="flex h-16 w-16 shrink-0 items-center justify-center rounded-2xl bg-gradient-to-br from-orange-primary to-amber-accent font-display text-xl font-extrabold text-white shadow-sm">
            {getInitials(profile?.fullName)}
          </div>
          <div>
            <h1 className="font-display text-2xl font-extrabold text-charcoal">
              {profile?.fullName ?? 'Your Profile'}
            </h1>
            <p className="text-sm text-muted">{profile?.email}</p>
            <div className="mt-2 flex flex-wrap items-center gap-2">
              {profile?.diet && <DietBadge diet={profile.diet} />}
              {profile?.city && (
                <span className="inline-flex items-center gap-1 rounded-full border border-border-warm bg-cream px-2.5 py-0.5 text-xs font-semibold text-charcoal-light">
                  <MapPin className="h-3 w-3 text-orange-primary" aria-hidden="true" />
                  {profile.city}
                </span>
              )}
              {profile?.defaultBudget != null && (
                <span className="inline-flex items-center gap-1 rounded-full border border-amber-200 bg-amber-soft px-2.5 py-0.5 text-xs font-semibold text-amber-900">
                  <Wallet className="h-3 w-3" aria-hidden="true" />
                  Budget: {formatINR(profile.defaultBudget)}
                </span>
              )}
            </div>
          </div>
        </div>

        <button
          type="button"
          onClick={handleLogout}
          className="btn-secondary text-sm text-crimson hover:border-red-200 hover:bg-crimson-soft"
        >
          <LogOut className="h-4 w-4" aria-hidden="true" />
          Sign Out
        </button>
      </div>

      {loadError && (
        <div
          role="alert"
          className="mb-6 flex items-center justify-between gap-3 rounded-xl border border-red-200 bg-crimson-soft px-4 py-3 text-sm text-crimson"
        >
          <span className="flex items-center gap-2">
            <AlertCircle className="h-4 w-4 shrink-0" aria-hidden="true" />
            {loadError}
          </span>
          <button
            type="button"
            onClick={() => void refreshProfile()}
            className="font-bold underline"
          >
            Retry
          </button>
        </div>
      )}

      {saveSuccess && (
        <div
          role="status"
          className="mb-6 flex items-start gap-2.5 rounded-xl border border-green-200 bg-sage-soft px-4 py-3 text-sm text-sage"
        >
          <CheckCircle2 className="mt-0.5 h-4 w-4 shrink-0" aria-hidden="true" />
          <span>{saveSuccess}</span>
        </div>
      )}

      {saveError && (
        <div
          role="alert"
          className="mb-6 flex items-start gap-2.5 rounded-xl border border-red-200 bg-crimson-soft px-4 py-3 text-sm text-crimson"
        >
          <AlertCircle className="mt-0.5 h-4 w-4 shrink-0" aria-hidden="true" />
          <span>{saveError}</span>
        </div>
      )}

      <form onSubmit={handleSubmit} className="space-y-6">
        {/* Personal & Delivery Details */}
        <section className="card-warm p-6">
          <div className="mb-4 flex items-center gap-2.5">
            <UserIcon className="h-5 w-5 text-orange-primary" aria-hidden="true" />
            <h2 className="font-display text-lg font-bold text-charcoal">
              Account &amp; Delivery Details
            </h2>
          </div>

          <div className="grid gap-4 sm:grid-cols-2">
            <div>
              <label
                htmlFor="profile-name"
                className="mb-1.5 block text-sm font-semibold text-charcoal"
              >
                Full name
              </label>
              <input
                id="profile-name"
                type="text"
                value={fullName}
                onChange={(e) => setFullName(e.target.value)}
                className="input-warm"
                required
              />
            </div>

            <div>
              <label
                htmlFor="profile-city"
                className="mb-1.5 block text-sm font-semibold text-charcoal"
              >
                City
              </label>
              {cities.length > 0 ? (
                <select
                  id="profile-city"
                  value={city}
                  onChange={(e) => setCity(e.target.value)}
                  className="input-warm"
                >
                  <option value="">Select your city</option>
                  {cities.map((c) => (
                    <option key={c} value={c}>
                      {c}
                    </option>
                  ))}
                </select>
              ) : (
                <input
                  id="profile-city"
                  type="text"
                  placeholder="e.g. Bengaluru"
                  value={city}
                  onChange={(e) => setCity(e.target.value)}
                  className="input-warm"
                />
              )}
            </div>

            <div className="sm:col-span-2">
              <label
                htmlFor="profile-address"
                className="mb-1.5 block text-sm font-semibold text-charcoal"
              >
                Delivery address
              </label>
              <textarea
                id="profile-address"
                rows={2}
                placeholder="House/flat number, street, landmark..."
                value={deliveryAddress}
                onChange={(e) => setDeliveryAddress(e.target.value)}
                className="input-warm resize-none"
              />
            </div>
          </div>
        </section>

        {/* Dietary Preference */}
        <section className="card-warm p-6">
          <div className="mb-1 flex items-center gap-2.5">
            <ShieldAlert className="h-5 w-5 text-sage" aria-hidden="true" />
            <h2 className="font-display text-lg font-bold text-charcoal">
              Dietary Preference
            </h2>
          </div>
          <p className="mb-4 text-sm text-muted">
            Enforced strictly in backend code before adding dishes to your cart or
            placing orders.
          </p>

          <div className="grid gap-3 sm:grid-cols-2">
            {DIET_OPTIONS.map((option) => {
              const selected = diet === option.value
              return (
                <button
                  key={option.value}
                  type="button"
                  onClick={() => setDiet(option.value)}
                  aria-pressed={selected}
                  className={`flex flex-col items-start gap-1 rounded-2xl border-2 p-4 text-left transition ${
                    selected
                      ? 'border-orange-primary bg-orange-soft/60 shadow-xs'
                      : 'border-border-warm bg-surface hover:border-orange-primary/40 hover:bg-cream'
                  }`}
                >
                  <div className="flex w-full items-center justify-between">
                    <DietBadge diet={option.value} size="md" />
                    <span
                      className={`h-4 w-4 rounded-full border-2 ${
                        selected
                          ? 'border-orange-primary bg-orange-primary'
                          : 'border-border-warm'
                      }`}
                      aria-hidden="true"
                    />
                  </div>
                  <p className="mt-1.5 text-xs text-muted">{option.description}</p>
                </button>
              )
            })}
          </div>
        </section>

        {/* Allergen Selection */}
        <section className="card-warm p-6">
          <h2 className="font-display text-lg font-bold text-charcoal">
            Allergens to Avoid
          </h2>
          <p className="mb-4 text-sm text-muted">
            Select any ingredients you are allergic to. Dishes containing listed
            tags will be automatically blocked by our Food Safety Guardian.
          </p>

          <div className="flex flex-wrap gap-2.5">
            {ALLERGEN_OPTIONS.map((item) => {
              const active = allergens.includes(item.value)
              return (
                <button
                  key={item.value}
                  type="button"
                  onClick={() => toggleAllergen(item.value)}
                  aria-pressed={active}
                  className={`rounded-full border px-4 py-2 text-sm font-semibold transition ${
                    active
                      ? 'border-crimson bg-crimson text-white shadow-xs'
                      : 'border-border-warm bg-surface text-charcoal hover:border-crimson/50 hover:bg-crimson-soft/50'
                  }`}
                >
                  {active ? `✕ Avoid ${item.label}` : item.label}
                </button>
              )
            })}
          </div>
        </section>

        {/* Default Food Budget */}
        <section className="card-warm p-6">
          <div className="mb-1 flex items-center gap-2.5">
            <Wallet className="h-5 w-5 text-amber-accent" aria-hidden="true" />
            <h2 className="font-display text-lg font-bold text-charcoal">
              Default Food Budget
            </h2>
          </div>
          <p className="mb-4 text-sm text-muted">
            Orders exceeding your personal budget show a warning, and orders above{' '}
            <strong className="text-charcoal">₹2,000</strong> always require extra
            explicit confirmation.
          </p>

          <div className="max-w-xs">
            <label
              htmlFor="profile-budget"
              className="mb-1.5 block text-sm font-semibold text-charcoal"
            >
              Budget limit (₹)
            </label>
            <input
              id="profile-budget"
              type="number"
              min="1"
              step="1"
              placeholder="e.g. 500"
              value={defaultBudget}
              onChange={(e) => {
                setDefaultBudget(e.target.value)
                setBudgetError(null)
              }}
              className={`input-warm ${budgetError ? 'border-crimson' : ''}`}
            />
            {budgetError && (
              <p className="mt-1 text-xs font-medium text-crimson">{budgetError}</p>
            )}
          </div>
        </section>

        <div className="flex items-center justify-end gap-3">
          <button
            type="submit"
            disabled={saving}
            className="btn-primary px-6 py-3 text-sm"
          >
            {saving ? (
              <>
                <Loader2 className="h-4 w-4 animate-spin" aria-hidden="true" />
                Saving preferences...
              </>
            ) : (
              <>
                <Save className="h-4 w-4" aria-hidden="true" />
                Save Preferences
              </>
            )}
          </button>
        </div>
      </form>
    </div>
  )
}
