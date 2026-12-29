import { useQueryClient } from '@tanstack/react-query'
import { useCallback, useEffect, useMemo, useState, type ReactNode } from 'react'
import { onSessionEnded, refreshSession, request, setSession } from '../api/client'
import type { Session } from '../api/types'
import { AuthContext } from './auth'

export function AuthProvider({ children }: { children: ReactNode }) {
  const queries = useQueryClient()
  const [session, setState] = useState<Session | null | undefined>(undefined)

  const change = useCallback(
    (next: Session | null) => {
      // Cached data belongs to the previous user, so it must not survive
      queries.clear()
      setSession(next)
      setState(next)
    },
    [queries],
  )

  useEffect(() => {
    onSessionEnded(() => change(null))
    refreshSession().then(setState, () => setState(null))
  }, [change])

  const auth = useMemo(
    () => ({
      session,
      signIn: change,
      signOut: async () => {
        await request('/auth/logout', { method: 'POST' })
        change(null)
      },
    }),
    [session, change],
  )

  return <AuthContext value={auth}>{children}</AuthContext>
}
