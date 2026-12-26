import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useState,
  type ReactNode,
} from 'react'
import { cartApi } from '../api/cartApi'
import { parseApiError } from '../api/client'
import type { CartResponse } from '../types/api'
import { useAuth } from './AuthContext'
import { useCelebration } from './CelebrationContext'

interface CartContextValue {
  cart: CartResponse | null
  itemCount: number
  isLoading: boolean
  error: string | null
  refreshCart: () => Promise<void>
  setCart: (cart: CartResponse | null) => void
  addItem: (dishId: string, quantity?: number) => Promise<CartResponse>
  updateQuantity: (dishId: string, quantity: number) => Promise<CartResponse>
  removeItem: (dishId: string) => Promise<CartResponse>
  clearCart: () => Promise<CartResponse>
}

const CartContext = createContext<CartContextValue | null>(null)

export function CartProvider({ children }: { children: ReactNode }) {
  const { isAuthenticated } = useAuth()
  const { celebrateAddToCart } = useCelebration()
  const [cart, setCart] = useState<CartResponse | null>(null)
  const [isLoading, setIsLoading] = useState(false)
  const [error, setError] = useState<string | null>(null)

  const refreshCart = useCallback(async () => {
    if (!isAuthenticated) {
      setCart(null)
      setError(null)
      return
    }
    setIsLoading(true)
    setError(null)
    try {
      const data = await cartApi.viewCart()
      setCart(data)
    } catch (err) {
      setError(parseApiError(err).message)
    } finally {
      setIsLoading(false)
    }
  }, [isAuthenticated])

  useEffect(() => {
    if (isAuthenticated) {
      void refreshCart()
    } else {
      setCart(null)
      setError(null)
    }
  }, [isAuthenticated, refreshCart])

  const addItem = useCallback(
    async (dishId: string, quantity = 1) => {
      const updated = await cartApi.addItem(dishId, quantity)
      setCart(updated)
      const matched = updated.items.find((i) => i.dishId === dishId)
      celebrateAddToCart(matched?.name)
      return updated
    },
    [celebrateAddToCart],
  )

  const updateQuantity = useCallback(async (dishId: string, quantity: number) => {
    const updated = await cartApi.updateItemQuantity(dishId, quantity)
    setCart(updated)
    return updated
  }, [])

  const removeItem = useCallback(async (dishId: string) => {
    const updated = await cartApi.removeItem(dishId)
    setCart(updated)
    return updated
  }, [])

  const clearCart = useCallback(async () => {
    const updated = await cartApi.clearCart()
    setCart(updated)
    return updated
  }, [])

  const itemCount = useMemo(
    () => cart?.items.reduce((sum, item) => sum + item.quantity, 0) ?? 0,
    [cart],
  )

  const value = useMemo<CartContextValue>(
    () => ({
      cart,
      itemCount,
      isLoading,
      error,
      refreshCart,
      setCart,
      addItem,
      updateQuantity,
      removeItem,
      clearCart,
    }),
    [
      cart,
      itemCount,
      isLoading,
      error,
      refreshCart,
      addItem,
      updateQuantity,
      removeItem,
      clearCart,
    ],
  )

  return <CartContext.Provider value={value}>{children}</CartContext.Provider>
}

export function useCart(): CartContextValue {
  const ctx = useContext(CartContext)
  if (!ctx) throw new Error('useCart must be used inside CartProvider')
  return ctx
}
