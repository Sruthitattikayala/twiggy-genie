import { apiClient } from './client'
import type { CartResponse } from '../types/api'

export const cartApi = {
  async viewCart(): Promise<CartResponse> {
    const { data } = await apiClient.get<CartResponse>('/api/cart')
    return data
  },

  async addItem(dishId: string, quantity: number): Promise<CartResponse> {
    const { data } = await apiClient.post<CartResponse>('/api/cart/items', {
      dishId,
      quantity,
    })
    return data
  },

  async updateItemQuantity(dishId: string, quantity: number): Promise<CartResponse> {
    const { data } = await apiClient.put<CartResponse>(
      `/api/cart/items/${encodeURIComponent(dishId)}`,
      { quantity },
    )
    return data
  },

  async removeItem(dishId: string): Promise<CartResponse> {
    const { data } = await apiClient.delete<CartResponse>(
      `/api/cart/items/${encodeURIComponent(dishId)}`,
    )
    return data
  },

  async clearCart(): Promise<CartResponse> {
    const { data } = await apiClient.delete<CartResponse>('/api/cart')
    return data
  },
}
