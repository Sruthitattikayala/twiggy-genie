import { apiClient } from './client'
import type {
  OrderView,
  PlaceRequest,
  PreviewRequest,
  PreviewResponse,
} from '../types/api'

export const orderApi = {
  async previewOrder(payload: PreviewRequest = {}): Promise<PreviewResponse> {
    const { data } = await apiClient.post<PreviewResponse>(
      '/api/orders/preview',
      payload,
    )
    return data
  },

  async placeOrder(payload: PlaceRequest): Promise<OrderView> {
    const { data } = await apiClient.post<OrderView>('/api/orders/place', payload)
    return data
  },

  async listOrders(): Promise<OrderView[]> {
    const { data } = await apiClient.get<OrderView[]>('/api/orders')
    return data
  },

  async trackOrder(orderId: string): Promise<OrderView> {
    const { data } = await apiClient.get<OrderView>(
      `/api/orders/${encodeURIComponent(orderId)}/track`,
    )
    return data
  },

  async cancelOrder(orderId: string, reason?: string): Promise<OrderView> {
    const { data } = await apiClient.post<OrderView>(
      `/api/orders/${encodeURIComponent(orderId)}/cancel`,
      { reason: reason?.trim() || undefined },
    )
    return data
  },
}
