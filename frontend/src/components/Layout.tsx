import { useQueryClient } from '@tanstack/react-query'
import { Suspense } from 'react'
import { Link, NavLink, Outlet, useNavigate } from 'react-router'
import { useAuth, useCanManage } from '../auth/auth'
import { useActiveAlerts } from '../lib/alerts'
import { roleNames } from '../lib/format'
import { useTopic } from '../live/live'

export function Layout() {
  const { session, signOut } = useAuth()
  const canManage = useCanManage()
  const navigate = useNavigate()
  const queries = useQueryClient()
  const unconfirmed = useActiveAlerts().data?.content.filter((alert) => alert.state !== 'ACKNOWLEDGED').length ?? 0

  // The message only says that something changed. The API decides what we may see
  useTopic(session ? `/topic/companies/${session.companyId}/alerts` : null, () =>
    queries.invalidateQueries({ queryKey: ['alerts'] }),
  )

  return (
    <>
      <header className="topbar">
        <Link to="/" className="brand">
          <img src="/favicon.svg" alt="" width="26" height="26" />
          TerraWatch
        </Link>
        <nav aria-label="Main">
          <NavLink to="/">Map</NavLink>
          {session && (
            <NavLink to="/alerts">
              Alerts
              {unconfirmed > 0 && (
                <span className="badge">
                  {unconfirmed}
                  <span className="visually-hidden"> not confirmed</span>
                </span>
              )}
            </NavLink>
          )}
          {session && <NavLink to="/sites">Sites</NavLink>}
          {session && <NavLink to="/ask">Ask</NavLink>}
          {canManage && <NavLink to="/reports">Reports</NavLink>}
          {canManage && <NavLink to="/import">Import</NavLink>}
          {canManage && <NavLink to="/team">Team</NavLink>}
        </nav>
        <div className="account">
          {session && (
            <>
              <span className="who">
                <strong>{session.user.fullName}</strong>
                <span>
                  {roleNames[session.user.role]}, {session.companyName}
                </span>
              </span>
              <button type="button" className="quiet" onClick={() => signOut().then(() => navigate('/'))}>
                Sign out
              </button>
            </>
          )}
          {session === null && (
            <Link to="/login" className="button">
              Sign in
            </Link>
          )}
        </div>
      </header>
      <Suspense fallback={<main className="page muted">Loading…</main>}>
        <Outlet />
      </Suspense>
    </>
  )
}
