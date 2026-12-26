import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useRef,
  useState,
  type ReactNode,
} from 'react'

export type CelebrationType = 'cart' | 'order_placed' | 'order_delivered'

export interface ActiveCelebration {
  id: number
  type: CelebrationType
  message: string
  subMessage?: string
  durationMs: number
}

interface CelebrationContextValue {
  active: ActiveCelebration | null
  cartBounceKey: number
  celebrateAddToCart: (dishName?: string) => void
  celebrateOrderPlaced: (orderNumber?: string) => void
  celebrateOrderDelivered: (orderId: string, orderNumber?: string) => void
  dismiss: () => void
}

const CelebrationContext = createContext<CelebrationContextValue | null>(null)
const DELIVERED_STORAGE_KEY = 'twiggy_genie_celebrated_deliveries'

function hasCelebratedDelivery(orderId: string): boolean {
  try {
    const raw = sessionStorage.getItem(DELIVERED_STORAGE_KEY)
    const ids = raw ? (JSON.parse(raw) as string[]) : []
    return ids.includes(orderId)
  } catch {
    return false
  }
}

function markDeliveryCelebrated(orderId: string): void {
  try {
    const raw = sessionStorage.getItem(DELIVERED_STORAGE_KEY)
    const ids = raw ? (JSON.parse(raw) as string[]) : []
    if (!ids.includes(orderId)) {
      ids.push(orderId)
      sessionStorage.setItem(DELIVERED_STORAGE_KEY, JSON.stringify(ids))
    }
  } catch {
    // Ignore storage quota / privacy errors
  }
}

export function CelebrationProvider({ children }: { children: ReactNode }) {
  const [active, setActive] = useState<ActiveCelebration | null>(null)
  const [cartBounceKey, setCartBounceKey] = useState(0)
  const timerRef = useRef<number | null>(null)
  const seqRef = useRef(1)

  const clearTimer = () => {
    if (timerRef.current != null) {
      window.clearTimeout(timerRef.current)
      timerRef.current = null
    }
  }

  const trigger = useCallback((next: Omit<ActiveCelebration, 'id'>) => {
    clearTimer()
    const id = seqRef.current++
    setActive({ ...next, id })
    timerRef.current = window.setTimeout(() => {
      setActive((current) => (current?.id === id ? null : current))
      timerRef.current = null
    }, next.durationMs)
  }, [])

  useEffect(() => () => clearTimer(), [])

  const celebrateAddToCart = useCallback(
    (dishName?: string) => {
      setCartBounceKey((k) => k + 1)
      trigger({
        type: 'cart',
        message: 'Yummy! Added to your cart! 🍕',
        subMessage: dishName ? dishName : undefined,
        durationMs: 2800,
      })
    },
    [trigger],
  )

  const celebrateOrderPlaced = useCallback(
    (orderNumber?: string) => {
      trigger({
        type: 'order_placed',
        message: 'Yay! Your food adventure has started! ❤️',
        subMessage: orderNumber ? `Order ${orderNumber} confirmed` : undefined,
        durationMs: 4200,
      })
    },
    [trigger],
  )

  const celebrateOrderDelivered = useCallback(
    (orderId: string, orderNumber?: string) => {
      if (!orderId || hasCelebratedDelivery(orderId)) return
      markDeliveryCelebrated(orderId)
      trigger({
        type: 'order_delivered',
        message: 'Delivered with love! Enjoy your meal! ❤️',
        subMessage: orderNumber ? `Order ${orderNumber} arrived` : undefined,
        durationMs: 4400,
      })
    },
    [trigger],
  )

  const dismiss = useCallback(() => {
    clearTimer()
    setActive(null)
  }, [])

  const value = useMemo<CelebrationContextValue>(
    () => ({
      active,
      cartBounceKey,
      celebrateAddToCart,
      celebrateOrderPlaced,
      celebrateOrderDelivered,
      dismiss,
    }),
    [
      active,
      cartBounceKey,
      celebrateAddToCart,
      celebrateOrderPlaced,
      celebrateOrderDelivered,
      dismiss,
    ],
  )

  return (
    <CelebrationContext.Provider value={value}>
      {children}
    </CelebrationContext.Provider>
  )
}

export function useCelebration(): CelebrationContextValue {
  const ctx = useContext(CelebrationContext)
  if (!ctx) throw new Error('useCelebration must be used inside CelebrationProvider')
  return ctx
}
