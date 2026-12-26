export type DietType = 'veg' | 'jain' | 'eggetarian' | 'nonveg'

export const DIET_OPTIONS: {
  value: DietType
  label: string
  description: string
}[] = [
  {
    value: 'veg',
    label: 'Vegetarian',
    description: 'Plant-based and dairy dishes (veg & Jain).',
  },
  {
    value: 'jain',
    label: 'Jain',
    description: 'Strictly Jain-friendly vegetarian dishes only.',
  },
  {
    value: 'eggetarian',
    label: 'Eggetarian',
    description: 'Vegetarian, Jain, and egg-based dishes.',
  },
  {
    value: 'nonveg',
    label: 'Non-Vegetarian',
    description: 'All dishes allowed (subject to allergen checks).',
  },
]

export const ALLERGEN_OPTIONS: { value: string; label: string }[] = [
  { value: 'dairy', label: 'Dairy' },
  { value: 'egg', label: 'Egg' },
  { value: 'gluten', label: 'Gluten' },
  { value: 'peanut', label: 'Peanut' },
  { value: 'shellfish', label: 'Shellfish' },
  { value: 'soy', label: 'Soy' },
  { value: 'tree_nut', label: 'Tree Nut' },
]

export interface ApiErrorBody {
  timestamp?: string
  status?: number
  error?: string
  message?: string
  fieldErrors?: Record<string, string>
}

/* ---------------- Auth ---------------- */

export interface RegisterRequest {
  fullName: string
  email: string
  password: string
  confirmPassword: string
}

export interface LoginRequest {
  email: string
  password: string
}

export interface UserSummary {
  id: string
  fullName: string
  email: string
  role: string
}

export interface AuthResponse {
  token: string
  tokenType: string
  expiresInSeconds: number
  user: UserSummary
}

/* ---------------- Profile ---------------- */

export interface ProfileResponse {
  id: string
  fullName: string
  email: string
  role: string
  deliveryAddress: string | null
  city: string | null
  diet: DietType
  allergens: string[]
  defaultBudget: number | null
  updatedAt: string | null
}

export interface UpdateProfileRequest {
  fullName?: string
  deliveryAddress?: string
  city?: string
  diet?: DietType
  allergens?: string[]
  defaultBudget?: number
}

/* ---------------- Catalog ---------------- */

export interface RestaurantDto {
  id: string
  dbId: string
  name: string
  city: string
  cuisine: string
  description: string
  rating: number | null
  openHours: string | null
  isOpen: boolean
  priceBand: number | null
  deliveryFee: number
  avgPrepMinutes: number
  distanceKm: number
  estimatedMinutes: number
  lat: number | null
  lng: number | null
}

export interface MenuItemDto {
  id: string
  dbId: string
  restaurantId: string
  restaurantName: string
  name: string
  dietType: string
  jainFriendly: boolean
  spiceLevel: number | null
  price: number
  prepMinutes: number | null
  rating: number | null
  allergens: string[]
  ingredientsVerified: boolean
  isAvailable: boolean
  estimatedMinutes: number
}

/* ---------------- Cart ---------------- */

export interface CartItemDto {
  dishId: string
  dishDbId: string
  name: string
  dietType: string
  jainFriendly: boolean
  allergens: string[]
  ingredientsVerified: boolean
  unitPrice: number
  quantity: number
  lineTotal: number
  prepMinutes: number
}

export interface CartResponse {
  cartId: string
  restaurantId: string | null
  restaurantDbId: string | null
  restaurantName: string | null
  restaurantOpen: boolean | null
  items: CartItemDto[]
  subtotal: number
  deliveryFee: number
  taxAmount: number
  totalAmount: number
  userBudget: number | null
  withinUserBudget: boolean | null
  requiresHighValueConfirmation: boolean
  safetyNotices: string[]
}

/* ---------------- Orders (typed for future phases) ---------------- */

export interface LineItem {
  dishId: string
  name: string
  unitPrice: number
  quantity: number
  lineTotal: number
  dietType: string
  allergens: string[]
}

export type OrderStatus =
  | 'PLACED'
  | 'ACCEPTED'
  | 'PREPARING'
  | 'OUT_FOR_DELIVERY'
  | 'DELIVERED'
  | 'CANCELLED'

export interface PreviewRequest {
  deliveryAddress?: string
  userLat?: number
  userLng?: number
  userCity?: string
}

export interface PlaceRequest {
  confirmationId: string
  userConfirmed: boolean
  highValueConfirmed?: boolean
  deliveryAddress?: string
}

export interface StatusEvent {
  status: OrderStatus | string
  note: string | null
  changedAt: string
}

export interface OrderView {
  id: string
  orderNumber: string
  restaurantId: string
  restaurantName: string
  status: OrderStatus | string
  cancellable: boolean
  deliveryAddress: string
  estimatedMinutes: number
  subtotal: number
  deliveryFee: number
  taxAmount: number
  totalAmount: number
  cancellationReason: string | null
  placedAt: string
  updatedAt: string
  items: LineItem[]
  timeline: StatusEvent[]
}

export interface PreviewResponse {
  confirmationId: string
  expiresAt: string
  restaurantId: string
  restaurantName: string
  deliveryAddress: string
  distanceKm: number
  estimatedMinutes: number
  items: LineItem[]
  subtotal: number
  deliveryFee: number
  taxAmount: number
  totalAmount: number
  userBudget: number | null
  withinUserBudget: boolean | null
  requiresHighValueConfirmation: boolean
  safetyNotices: string[]
}

export interface BudgetAssessment {
  totalAmount: number
  userBudget: number | null
  remainingBudget: number | null
  withinUserBudget: boolean
  requiresHighValueConfirmation: boolean
  highValueThreshold: number
  message: string
}

export interface AlternativeSuggestion {
  dishId: string
  dishName: string
  restaurantId: string
  restaurantName: string
  price: number
  dietType: string
  jainFriendly: boolean
  spiceLevel: number | null
  rating: number | null
  estimatedMinutes: number
  allergens: string[]
  ingredientsVerified: boolean
  reason: string
}

/* ---------------- AI Chat (typed for future chatbot phase) ---------------- */

export interface ToolTraceEntry {
  toolName: string
  outcome: 'OK' | 'BLOCKED' | 'NEEDS_CONFIRMATION' | 'ERROR' | string
  arguments: string
  summary: string
  durationMs: number
}

export interface ChatRequest {
  conversationId?: string | null
  message: string
  userConfirmed?: boolean
  highValueConfirmed?: boolean
}

export interface ChatMessageView {
  id: string
  role: 'USER' | 'ASSISTANT' | 'SYSTEM' | string
  content: string
  createdAt: string
}

export interface ConversationSummary {
  conversationId: string
  lastMessage: string
  updatedAt: string
}

export interface ToolLogView {
  id: string
  toolName: string
  argumentsJson: string | null
  resultSummary: string | null
  outcome: 'OK' | 'BLOCKED' | 'NEEDS_CONFIRMATION' | 'ERROR' | string
  durationMs: number | null
  createdAt: string
}

export interface ChatResponse {
  conversationId: string
  reply: string
  toolTrace: ToolTraceEntry[]
  promptInjectionDetected: boolean
  currentCart: CartResponse
  budgetAssessment: BudgetAssessment
  pendingPreview: PreviewResponse | null
  alternatives: AlternativeSuggestion[]
  requiresConfirmation: boolean
  requiresHighValueConfirmation: boolean
  degraded: boolean
}
