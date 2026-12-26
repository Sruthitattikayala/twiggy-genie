import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useState,
  type ReactNode,
} from 'react'
import { parseApiError } from '../api/client'
import { profileApi } from '../api/profileApi'
import type { ProfileResponse, UpdateProfileRequest } from '../types/api'
import { useAuth } from './AuthContext'

interface ProfileContextValue {
  profile: ProfileResponse | null
  isLoading: boolean
  error: string | null
  refreshProfile: () => Promise<void>
  updateProfile: (payload: UpdateProfileRequest) => Promise<ProfileResponse>
}

const ProfileContext = createContext<ProfileContextValue | null>(null)

export function ProfileProvider({ children }: { children: ReactNode }) {
  const { isAuthenticated, syncUserName } = useAuth()
  const [profile, setProfile] = useState<ProfileResponse | null>(null)
  const [isLoading, setIsLoading] = useState(false)
  const [error, setError] = useState<string | null>(null)

  const refreshProfile = useCallback(async () => {
    if (!isAuthenticated) {
      setProfile(null)
      setError(null)
      return
    }
    setIsLoading(true)
    setError(null)
    try {
      const data = await profileApi.getProfile()
      setProfile(data)
      syncUserName(data.fullName)
    } catch (err) {
      setError(parseApiError(err).message)
    } finally {
      setIsLoading(false)
    }
  }, [isAuthenticated, syncUserName])

  useEffect(() => {
    if (isAuthenticated) {
      void refreshProfile()
    } else {
      setProfile(null)
      setError(null)
    }
  }, [isAuthenticated, refreshProfile])

  const updateProfile = useCallback(
    async (payload: UpdateProfileRequest) => {
      const updated = await profileApi.updateProfile(payload)
      setProfile(updated)
      syncUserName(updated.fullName)
      return updated
    },
    [syncUserName],
  )

  const value = useMemo<ProfileContextValue>(
    () => ({
      profile,
      isLoading,
      error,
      refreshProfile,
      updateProfile,
    }),
    [profile, isLoading, error, refreshProfile, updateProfile],
  )

  return (
    <ProfileContext.Provider value={value}>{children}</ProfileContext.Provider>
  )
}

export function useProfile(): ProfileContextValue {
  const ctx = useContext(ProfileContext)
  if (!ctx) throw new Error('useProfile must be used inside ProfileProvider')
  return ctx
}
