import { createContext, useCallback, useContext, useEffect, useMemo, useState, type ReactNode } from 'react'
import { useQueryClient } from '@tanstack/react-query'
import { authApi } from '../../api/auth'
import { onSessionExpired } from '../../api/client'
import type { AuthResponse } from '../../api/types'
import { clearPersistedCache } from '../../lib/persist'
import { REFRESH_KEY, readUser, session, type SessionUser } from '../../api/session'
import { clearDemoData } from './demo'

interface AuthContextValue {
  user: SessionUser | null
  login: (v: { username: string; password: string }) => Promise<void>
  loginDemo: () => Promise<void>
  register: (v: { username: string; email: string; password: string }) => Promise<string>
  logout: () => Promise<void>
}

const AuthContext = createContext<AuthContextValue | null>(null)

export function AuthProvider({ children }: { children: ReactNode }) {
  const qc = useQueryClient()
  const [user, setUser] = useState<SessionUser | null>(() => (session.refresh ? readUser() : null))

  const drop = useCallback(() => {
    setUser(null)
    qc.clear()
    clearPersistedCache()
    if (user?.demo) clearDemoData(user.id)
  }, [qc, user])

  useEffect(() => {
    const off = onSessionExpired(drop)
    // В другой вкладке могли выйти, войти под другим именем или просто обновить токен.
    const onStorage = (e: StorageEvent) => {
      if (e.key !== REFRESH_KEY) return
      const next = session.refresh ? readUser() : null
      if (user?.id === next?.id) return
      if (user) drop()
      setUser(next)
    }
    window.addEventListener('storage', onStorage)
    return () => {
      off()
      window.removeEventListener('storage', onStorage)
    }
  }, [drop, user])

  const start = useCallback(({ accessToken, refreshToken }: AuthResponse) => {
    const next = accessToken && readUser(accessToken)
    if (!next || !refreshToken) throw new Error('Не удалось начать сессию. Попробуйте ещё раз.')
    session.set(accessToken, refreshToken)
    setUser(next)
  }, [])

  const value = useMemo<AuthContextValue>(
    () => ({
      user,
      async login(v) {
        start(await authApi.login(v))
      },
      async loginDemo() {
        start(await authApi.loginDemo())
      },
      async register(v) {
        const { message } = await authApi.register(v)
        return message
      },
      async logout() {
        const rt = session.refresh
        session.clear()
        drop()
        if (rt) await authApi.logout(rt)
      },
    }),
    [user, start, drop],
  )

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}

export function useAuth() {
  const ctx = useContext(AuthContext)
  if (!ctx) throw new Error('useAuth нужно вызывать внутри AuthProvider')
  return ctx
}

export function useUserId(): number | null {
  return useAuth().user?.id ?? null
}
