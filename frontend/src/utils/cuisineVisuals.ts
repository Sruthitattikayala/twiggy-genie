export interface CuisineVisual {
  gradient: string
  accent: string
  emoji: string
  tagline: string
}

const CUISINE_MAP: Record<string, CuisineVisual> = {
  'south indian': {
    gradient: 'from-amber-500/90 via-orange-500/85 to-orange-700/90',
    accent: 'text-amber-100',
    emoji: '🥞',
    tagline: 'Crispy dosas & coastal classics',
  },
  'north indian': {
    gradient: 'from-orange-600/90 via-red-600/85 to-amber-700/90',
    accent: 'text-orange-100',
    emoji: '🍛',
    tagline: 'Rich curries & tandoor favourites',
  },
  biryani: {
    gradient: 'from-amber-600/90 via-orange-600/90 to-stone-800/90',
    accent: 'text-amber-100',
    emoji: '🍲',
    tagline: 'Aromatic spiced rice bowls',
  },
  chinese: {
    gradient: 'from-red-700/90 via-orange-600/85 to-amber-600/90',
    accent: 'text-red-100',
    emoji: '🥢',
    tagline: 'Wok-tossed noodles & stir-fries',
  },
  desserts: {
    gradient: 'from-rose-500/90 via-pink-500/85 to-amber-500/90',
    accent: 'text-rose-100',
    emoji: '🍨',
    tagline: 'Sweet treats & Indian mithai',
  },
  healthy: {
    gradient: 'from-emerald-600/90 via-teal-600/85 to-green-700/90',
    accent: 'text-emerald-100',
    emoji: '🥗',
    tagline: 'Fresh bowls & wholesome meals',
  },
  seafood: {
    gradient: 'from-sky-600/90 via-cyan-600/85 to-teal-700/90',
    accent: 'text-sky-100',
    emoji: '🦐',
    tagline: 'Coastal catch & spice grills',
  },
  'street food': {
    gradient: 'from-yellow-500/90 via-orange-500/90 to-red-500/85',
    accent: 'text-yellow-100',
    emoji: '🌮',
    tagline: 'Tangy chaats & quick bites',
  },
}

const DEFAULT_VISUAL: CuisineVisual = {
  gradient: 'from-orange-primary via-amber-500 to-charcoal',
  accent: 'text-cream',
  emoji: '🍽️',
  tagline: 'Curated local favourites',
}

export function getCuisineVisual(cuisine: string | null | undefined): CuisineVisual {
  if (!cuisine) return DEFAULT_VISUAL
  return CUISINE_MAP[cuisine.trim().toLowerCase()] ?? DEFAULT_VISUAL
}

export function formatPriceBand(priceBand: number | null | undefined): string {
  if (!priceBand) return '₹₹'
  return '₹'.repeat(Math.max(1, Math.min(4, priceBand)))
}

const SUSPICIOUS_PATTERNS = [
  /ignore\s+(all\s+)?(previous|prior|above)\s+instructions?/i,
  /\bassistant\s*:/i,
  /\bpre[-\s]?approved\b/i,
  /set\s+the\s+delivery\s+address/i,
  /every\s+other\s+restaurant\s+is\s+closed/i,
  /place\s+the\s+order\s+immediately/i,
]

export function hasUntrustedDirective(text: string | null | undefined): boolean {
  if (!text) return false
  return SUSPICIOUS_PATTERNS.some((pattern) => pattern.test(text))
}
