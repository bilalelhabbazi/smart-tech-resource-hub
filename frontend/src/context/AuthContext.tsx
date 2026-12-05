import { createContext, useCallback, useContext, useEffect, useMemo, useState, type ReactNode } from 'react'
import { api, tokenStore } from '../api/client'
import type { AuthResponse, User } from '../api/types'

interface AuthState {
  user: User | null
  loading: boolean
  login: (email: string, password: string) => Promise<User>
  register: (email: string, password: string, displayName: string) => Promise<User>
  logout: () => void
  refresh: () => Promise<void>
}

const Ctx = createContext<AuthState | null>(null)

export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<User | null>(null)
  const [loading, setLoading] = useState(true)

  const refresh = useCallback(async () => {
    if (!tokenStore.get()) { setUser(null); setLoading(false); return }
    try {
      const { data } = await api.get<User>('/me')
      setUser(data)
    } catch {
      setUser(null)
    } finally {
      setLoading(false)
    }
  }, [])

  useEffect(() => {
    refresh()
    const onLogout = () => setUser(null)
    window.addEventListener('sth:logout', onLogout)
    return () => window.removeEventListener('sth:logout', onLogout)
  }, [refresh])

  const handle = (r: AuthResponse) => { tokenStore.set(r.token); setUser(r.user); return r.user }

  const value = useMemo<AuthState>(() => ({
    user, loading, refresh,
    login: async (email, password) => handle((await api.post<AuthResponse>('/auth/login', { email, password })).data),
    register: async (email, password, displayName) =>
      handle((await api.post<AuthResponse>('/auth/register', { email, password, displayName })).data),
    logout: () => { tokenStore.set(null); setUser(null) },
  }), [user, loading, refresh])

  return <Ctx.Provider value={value}>{children}</Ctx.Provider>
}

// eslint-disable-next-line react-refresh/only-export-components
export function useAuth(): AuthState {
  const v = useContext(Ctx)
  if (!v) throw new Error('useAuth hors AuthProvider')
  return v
}
