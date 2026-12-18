import * as React from 'react'
import { api, tokenStore, type AuthPayload, type UserMe } from '@/lib/api'

export interface RegisterInput {
  fullName: string
  email: string
  password: string
  role: 'CANDIDATE' | 'RECRUITER'
  companyName?: string
}

interface AuthApi {
  user: UserMe | null
  ready: boolean
  login: (email: string, password: string) => Promise<UserMe>
  register: (input: RegisterInput) => Promise<UserMe>
  logout: () => Promise<void>
  refreshUser: () => Promise<void>
  hasRole: (role: string) => boolean
  homeFor: (user?: UserMe | null) => string
}

const AuthContext = React.createContext<AuthApi | null>(null)

export function homeForUser(user: UserMe | null | undefined): string {
  if (!user) return '/login'
  if (user.roles.includes('ADMIN')) return '/admin'
  if (user.roles.includes('RECRUITER')) return '/recruiter'
  if (user.roles.includes('CANDIDATE')) return '/candidate'
  return '/'
}

export function AuthProvider({ children }: { children: React.ReactNode }) {
  const [user, setUser] = React.useState<UserMe | null>(() => tokenStore.user())
  const [ready, setReady] = React.useState<boolean>(() => !tokenStore.access())

  React.useEffect(() => {
    let cancelled = false
    async function check() {
      if (!tokenStore.access()) {
        setReady(true)
        return
      }
      try {
        const me = await api.get<UserMe>('/auth/me')
        if (cancelled) return
        tokenStore.setUser(me)
        setUser(me)
      } catch {
        if (cancelled) return
        setUser(null)
      } finally {
        if (!cancelled) setReady(true)
      }
    }
    void check()
    const onLogout = () => setUser(null)
    window.addEventListener('hs:logout', onLogout)
    return () => {
      cancelled = true
      window.removeEventListener('hs:logout', onLogout)
    }
  }, [])

  const login = React.useCallback(async (email: string, password: string) => {
    const payload = await api.post<AuthPayload>('/auth/login', { email, password }, { auth: false })
    tokenStore.set(payload)
    setUser(payload.user)
    return payload.user
  }, [])

  const register = React.useCallback(async (input: RegisterInput) => {
    const payload = await api.post<AuthPayload>('/auth/register', input, { auth: false })
    tokenStore.set(payload)
    setUser(payload.user)
    return payload.user
  }, [])

  const logout = React.useCallback(async () => {
    const refreshToken = tokenStore.refresh()
    try {
      if (refreshToken) await api.post('/auth/logout', { refreshToken }, { auth: false })
    } catch {
      // ignore network errors on logout
    }
    tokenStore.clear()
    setUser(null)
  }, [])

  const refreshUser = React.useCallback(async () => {
    try {
      const me = await api.get<UserMe>('/auth/me')
      tokenStore.setUser(me)
      setUser(me)
    } catch {
      // handled by api layer (401 clears session)
    }
  }, [])

  const hasRole = React.useCallback((role: string) => !!user?.roles.includes(role), [user])

  const apiValue = React.useMemo<AuthApi>(() => ({
    user,
    ready,
    login,
    register,
    logout,
    refreshUser,
    hasRole,
    homeFor: (u?: UserMe | null) => homeForUser(u === undefined ? user : u),
  }), [user, ready, login, register, logout, refreshUser, hasRole])

  return <AuthContext.Provider value={apiValue}>{children}</AuthContext.Provider>
}

export function useAuth(): AuthApi {
  const ctx = React.useContext(AuthContext)
  if (!ctx) throw new Error('useAuth must be used inside AuthProvider')
  return ctx
}
