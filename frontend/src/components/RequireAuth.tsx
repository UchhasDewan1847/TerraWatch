import type { ReactNode } from 'react'
import { Navigate, useLocation } from 'react-router'
import { useAuth, useCanManage } from '../auth/auth'

export function RequireAuth({ manager = false, children }: { manager?: boolean; children: ReactNode }) {
  const { session } = useAuth()
  const canManage = useCanManage()
  const location = useLocation()

  if (session === undefined) return <p className="page muted">Loading…</p>
  if (session === null) return <Navigate to="/login" replace state={{ from: location.pathname }} />
  if (manager && !canManage) return <Navigate to="/" replace />
  return children
}
