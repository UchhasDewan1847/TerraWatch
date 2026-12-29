import { createContext, useContext } from 'react'
import type { Session } from '../api/types'

export interface Auth {
  /** undefined while we check for an existing session */
  session: Session | null | undefined
  signIn: (session: Session) => void
  signOut: () => Promise<void>
}

export const AuthContext = createContext<Auth | null>(null)

export function useAuth(): Auth {
  const auth = useContext(AuthContext)
  if (!auth) throw new Error('useAuth must be used inside AuthProvider')
  return auth
}

/** The server enforces permissions. This only decides which buttons to show. */
export function useCanManage() {
  const role = useAuth().session?.user.role
  return role === 'SAFETY_MANAGER' || role === 'COMPANY_ADMIN'
}
