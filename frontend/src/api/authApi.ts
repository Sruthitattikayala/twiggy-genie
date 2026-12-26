import { apiClient } from './client'
import type {
  AuthResponse,
  LoginRequest,
  RegisterRequest,
  UserSummary,
} from '../types/api'

export const authApi = {
  async register(payload: RegisterRequest): Promise<UserSummary> {
    const { data } = await apiClient.post<UserSummary>('/api/auth/register', payload)
    return data
  },

  async login(payload: LoginRequest): Promise<AuthResponse> {
    const { data } = await apiClient.post<AuthResponse>('/api/auth/login', payload)
    return data
  },
}
