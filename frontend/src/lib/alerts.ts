import { useQuery } from '@tanstack/react-query'
import { request } from '../api/client'
import type { Alert, Page } from '../api/types'
import { useAuth } from '../auth/auth'
import { useLive } from '../live/live'

/** Live news makes asking often unnecessary, but news can get lost, so we still ask. */
export function pollEvery(connected: boolean) {
  return connected ? 60_000 : 10_000
}

/** Used by both the menu and the Alerts page. React Query sends only one request. */
export function useActiveAlerts() {
  const { session } = useAuth()
  const { connected } = useLive()
  return useQuery({
    queryKey: ['alerts', 'active'],
    queryFn: () => request<Page<Alert>>('/alerts?active=true&size=100'),
    enabled: Boolean(session),
    refetchInterval: pollEvery(connected),
  })
}
