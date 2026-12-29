import type { Role } from '../api/types'

export const roleNames: Record<Role, string> = {
  SUPERVISOR: 'Supervisor',
  SAFETY_MANAGER: 'Safety manager',
  COMPANY_ADMIN: 'Company admin',
  PLATFORM_ADMIN: 'Platform admin',
}

/** The roles a company can give to its own people. */
export const companyRoles: Role[] = ['SUPERVISOR', 'SAFETY_MANAGER', 'COMPANY_ADMIN']

export const magnitudeBands = [
  { from: 6, label: '6 and above', color: '#7d1431' },
  { from: 4.5, label: '4.5 to 5.9', color: '#cf3a2b' },
  { from: 3, label: '3 to 4.4', color: '#ea7a2e' },
  { from: -Infinity, label: 'Below 3', color: '#f2b84b' },
]

export function magnitudeColor(magnitude: number | null) {
  return magnitudeBands.find((band) => (magnitude ?? 0) >= band.from)!.color
}

export function formatMagnitude(magnitude: number | null) {
  return magnitude === null ? '–' : magnitude.toFixed(1)
}

const relative = new Intl.RelativeTimeFormat('en', { numeric: 'auto' })

export function timeAgo(iso: string, now = Date.now()) {
  const minutes = Math.round((new Date(iso).getTime() - now) / 60_000)
  if (Math.abs(minutes) < 60) return relative.format(minutes, 'minute')
  const hours = Math.round(minutes / 60)
  return Math.abs(hours) < 48 ? relative.format(hours, 'hour') : relative.format(Math.round(hours / 24), 'day')
}
