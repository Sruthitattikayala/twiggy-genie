import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useState,
  type ReactNode,
} from 'react'
import { authApi } from '../api/authApi'
import {
  setUnauthorizedHandler,
  TOKEN_STORAGE_KEY,
  USER_STORAGE_KEY,
} from '../api/client'
import type {
  LoginRequest,
  RegisterRequest,
  UserSummary,
} from '../types/api'

interface AuthContextValue {
  token: string | null
  user: UserSummary | null
  isAuthenticated: boolean
  isInitializing: boolean
  sessionNotice: string | null
  clearSessionNotice: () => void
  login: (credentials: LoginRequest) => Promise<void>
  register: (payload: RegisterRequest) => Promise<UserSummary>
  logout: (notice?: string) => void
  syncUserName: (fullName: string) => void
}

const AuthContext = createContext<AuthContextValue | null>(null)

function isTokenExpired(jwt: string): boolean {
  try {
    const parts = jwt.split('.')
    if (parts.length !== 3) return true
    const payloadJson = atob(parts[1].replace(/-/g, '+').replace(/_/g, '/'))
    const payload = JSON.parse(payloadJson) as { exp?: number }
    if (!payload.exp) return false
    return Date.now() >= payload.exp * 1000
  } catch {
    return true
  }
}

export function AuthProvider({ children }: { children: ReactNode }) {
  const [token, setToken] = useState<string | null>(null)
  const [user, setUser] = useState<UserSummary | null>(null)
  const [isInitializing, setIsInitializing] = useState(true)
  const [sessionNotice, setSessionNotice] = useState<string | null>(null)

  const clearAuthStorage = useCallback(() => {
    localStorage.removeItem(TOKEN_STORAGE_KEY)
    localStorage.removeItem(USER_STORAGE_KEY)
  }, [])

  const logout = useCallback(
    (notice?: string) => {
      clearAuthStorage()
      setToken(null)
      setUser(null)
      if (notice) {
        setSessionNotice(notice)
      }
    },
    [clearAuthStorage],
  )

  useEffect(() => {
    const storedToken = localStorage.getItem(TOKEN_STORAGE_KEY)
    const storedUserRaw = localStorage.getItem(USER_STORAGE_KEY)

    if (storedToken && !isTokenExpired(storedToken)) {
      setToken(storedToken)
      if (storedUserRaw) {
        try {
          setUser(JSON.parse(storedUserRaw) as UserSummary)
        } catch {
          localStorage.removeItem(USER_STORAGE_KEY)
        }
      }
    } else if (storedToken) {
      clearAuthStorage()
      setSessionNotice('Your previous session expired. Please sign in again.')
    }
    setIsInitializing(false)
  }, [clearAuthStorage])

  useEffect(() => {
    setUnauthorizedHandler(() => {
      logout('Your session expired. Please sign in again.')
    })
    return () => setUnauthorizedHandler(null)
  }, [logout])

  const login = useCallback(async (credentials: LoginRequest) => {
    const response = await authApi.login(credentials)
    localStorage.setItem(TOKEN_STORAGE_KEY, response.token)
    localStorage.setItem(USER_STORAGE_KEY, JSON.stringify(response.user))
    setToken(response.token)
    setUser(response.user)
    setSessionNotice(null)
  }, [])

  const register = useCallback(async (payload: RegisterRequest) => {
    return authApi.register(payload)
  }, [])

  const syncUserName = useCallback((fullName: string) => {
    setUser((prev) => {
      if (!prev) return prev
      const updated = { ...prev, fullName }
      localStorage.setItem(USER_STORAGE_KEY, JSON.stringify(updated))
      return updated
    })
  }, [])

  const clearSessionNotice = useCallback(() => {
    setSessionNotice(null)
  }, [])

  const value = useMemo<AuthContextValue>(
    () => ({
      token,
      user,
      isAuthenticated: Boolean(token),
      isInitializing,
      sessionNotice,
      clearSessionNotice,
      login,
      register,
      logout,
      syncUserName,
    }),
    [
      token,
      user,
      isInitializing,
      sessionNotice,
      clearSessionNotice,
      login,
      register,
      logout,
      syncUserName,
    ],
  )

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}

export function useAuth(): AuthContextValue {
  const ctx = useContext(AuthContext)
  if (!ctx) throw new Error('useAuth must be used inside AuthProvider')
  return ctx
}
