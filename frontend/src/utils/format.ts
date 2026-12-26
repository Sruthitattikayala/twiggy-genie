import type { DietType } from '../types/api'

export function formatINR(amount: number | null | undefined): string {
  if (amount == null || Number.isNaN(amount)) return '₹0'
  return new Intl.NumberFormat('en-IN', {
    style: 'currency',
    currency: 'INR',
    maximumFractionDigits: amount % 1 === 0 ? 0 : 2,
  }).format(amount)
}

export function formatDietLabel(diet: string | null | undefined): string {
  switch ((diet ?? '').toLowerCase()) {
    case 'veg':
      return 'Vegetarian'
    case 'jain':
      return 'Jain'
    case 'eggetarian':
    case 'egg':
      return 'Eggetarian'
    case 'nonveg':
      return 'Non-Veg'
    default:
      return diet ?? 'Unknown'
  }
}

export function formatAllergenLabel(allergen: string): string {
  return allergen
    .replace(/_/g, ' ')
    .replace(/\b\w/g, (ch) => ch.toUpperCase())
}

export function getDietBadgeClasses(diet: DietType | string): string {
  switch (diet.toLowerCase()) {
    case 'jain':
      return 'bg-emerald-100 text-emerald-800 border-emerald-200'
    case 'veg':
      return 'bg-sage-soft text-sage border-green-200'
    case 'eggetarian':
    case 'egg':
      return 'bg-amber-soft text-amber-800 border-amber-200'
    case 'nonveg':
      return 'bg-crimson-soft text-crimson border-red-200'
    default:
      return 'bg-cream-dark text-charcoal border-border-warm'
  }
}

export function getInitials(fullName: string | null | undefined): string {
  if (!fullName) return 'TG'
  const parts = fullName.trim().split(/\s+/).filter(Boolean)
  if (parts.length === 1) return parts[0].slice(0, 2).toUpperCase()
  return `${parts[0][0]}${parts[parts.length - 1][0]}`.toUpperCase()
}
