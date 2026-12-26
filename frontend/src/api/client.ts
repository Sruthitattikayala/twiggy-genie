import axios, { AxiosError } from 'axios'
import type { ApiErrorBody } from '../types/api'

export const TOKEN_STORAGE_KEY = 'twiggy_genie_jwt'
export const USER_STORAGE_KEY = 'twiggy_genie_user'

const baseURL = (import.meta.env.VITE_API_BASE_URL ?? '').trim()

export const apiClient = axios.create({
  baseURL,
  timeout: 30000,
  headers: {
    'Content-Type': 'application/json',
    Accept: 'application/json',
  },
})

let onUnauthorizedCallback: (() => void) | null = null

export function setUnauthorizedHandler(handler: (() => void) | null): void {
  onUnauthorizedCallback = handler
}

apiClient.interceptors.request.use((config) => {
  const token = localStorage.getItem(TOKEN_STORAGE_KEY)
  if (token) {
    config.headers.Authorization = `Bearer ${token}`
  }
  return config
})

apiClient.interceptors.response.use(
  (response) => response,
  (error: AxiosError<ApiErrorBody>) => {
    const status = error.response?.status
    const url = error.config?.url ?? ''
    const isAuthEndpoint =
      url.includes('/api/auth/login') || url.includes('/api/auth/register')

    if (status === 401 && !isAuthEndpoint && onUnauthorizedCallback) {
      onUnauthorizedCallback()
    }
    return Promise.reject(error)
  },
)

export interface ParsedApiError {
  message: string
  status?: number
  fieldErrors?: Record<string, string>
}

export function parseApiError(error: unknown): ParsedApiError {
  if (axios.isAxiosError<ApiErrorBody>(error)) {
    const status = error.response?.status
    const data = error.response?.data

    if (!error.response) {
      return {
        message:
          'Unable to reach the Twiggy Genie server. Please ensure the Spring Boot backend is running on port 8080.',
      }
    }

    if (data?.message) {
      return {
        message: data.message,
        status,
        fieldErrors: data.fieldErrors,
      }
    }

    if (status === 401) {
      return { message: 'Your session has expired. Please sign in again.', status }
    }
    if (status === 403) {
      return { message: 'You do not have permission to perform this action.', status }
    }
    if (status === 404) {
      return { message: 'The requested resource was not found.', status }
    }
    return {
      message: `Request failed with status ${status}. Please try again.`,
      status,
    }
  }

  if (error instanceof Error) {
    return { message: error.message }
  }
  return { message: 'An unexpected error occurred. Please try again.' }
}
