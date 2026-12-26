import { apiClient } from './client'
import type { AlternativeSuggestion, BudgetAssessment } from '../types/api'

export const safeguardApi = {
  async getAlternatives(dishId: string, limit = 5): Promise<AlternativeSuggestion[]> {
    const { data } = await apiClient.get<AlternativeSuggestion[]>(
      `/api/safeguards/alternatives/${encodeURIComponent(dishId)}`,
      { params: { limit } },
    )
    return data
  },

  async getBudgetAssessment(): Promise<BudgetAssessment> {
    const { data } = await apiClient.get<BudgetAssessment>('/api/safeguards/budget')
    return data
  },
}
