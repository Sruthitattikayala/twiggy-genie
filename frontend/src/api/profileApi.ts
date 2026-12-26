import { apiClient } from './client'
import type { ProfileResponse, UpdateProfileRequest } from '../types/api'

export const profileApi = {
  async getProfile(): Promise<ProfileResponse> {
    const { data } = await apiClient.get<ProfileResponse>('/api/profile')
    return data
  },

  async updateProfile(payload: UpdateProfileRequest): Promise<ProfileResponse> {
    const { data } = await apiClient.put<ProfileResponse>('/api/profile', payload)
    return data
  },
}
