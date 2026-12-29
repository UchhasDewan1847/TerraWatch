import type { Session } from './types'

const BASE = '/api/v1'

export class ApiError extends Error {
  readonly status: number
  readonly errors: string[]

  constructor(status: number, message: string, errors: string[] = []) {
    super(message)
    this.status = status
    this.errors = errors
  }
}

// The access token stays in memory, never in localStorage, where any injected
// script could read it later. After a page reload, the refresh cookie gets a new one.
let accessToken: string | null = null
let refreshing: Promise<Session | null> | null = null
let sessionEnded: () => void = () => {}

export function setSession(session: Session | null) {
  accessToken = session?.accessToken ?? null
}

export function currentToken() {
  return accessToken
}

export function onSessionEnded(listener: () => void) {
  sessionEnded = listener
}

/** Sends a request, renewing the access token once if it has expired. */
export async function request<T>(path: string, options: { method?: string; body?: unknown } = {}): Promise<T> {
  const usedToken = accessToken
  let response = await send(path, options)
  if (response.status === 401 && usedToken) {
    // Another request may already have renewed it while this one was waiting
    const renewed = accessToken !== usedToken || (await refreshSession()) !== null
    if (!renewed) {
      sessionEnded()
      throw new ApiError(401, 'Your session has ended. Please sign in again.')
    }
    response = await send(path, options)
  }
  return read<T>(response)
}

/** For the live connection, which finds out in its own way that the token has expired. */
export async function renewToken() {
  if ((await refreshSession()) === null) sessionEnded()
}

/** Refresh tokens work once, so simultaneous callers must share one request. */
export function refreshSession(): Promise<Session | null> {
  refreshing ??= acrossTabs(async () => {
    const response = await fetch(`${BASE}/auth/refresh`, { method: 'POST' })
    const session = response.status === 401 ? null : await read<Session>(response)
    setSession(session)
    return session
  }).finally(() => {
    refreshing = null
  })
  return refreshing
}

/** Makes other tabs wait, because they all use the same refresh cookie. */
function acrossTabs<T>(action: () => Promise<T>): Promise<T> {
  const locks = globalThis.navigator?.locks
  return locks ? (locks.request('terrawatch-refresh', action) as Promise<T>) : action()
}

function send(path: string, { method = 'GET', body }: { method?: string; body?: unknown }) {
  const headers: Record<string, string> = {}
  // The browser sets the type for a form itself, including the boundary between its parts
  const isForm = body instanceof FormData
  if (body !== undefined && !isForm) headers['Content-Type'] = 'application/json'
  // Auth endpoints rely on the password or cookie, and would reject an expired token
  if (accessToken && !path.startsWith('/auth/')) headers.Authorization = `Bearer ${accessToken}`
  return fetch(BASE + path, { method, headers, body: isForm || body === undefined ? body : JSON.stringify(body) })
}

async function read<T>(response: Response): Promise<T> {
  const text = await response.text()
  if (response.ok) return (text ? JSON.parse(text) : undefined) as T
  let problem: { detail?: string; errors?: string[] } = {}
  try {
    problem = JSON.parse(text)
  } catch {
    // Not every error has a JSON body, for example when the server is down
  }
  const fallback =
    response.status === 403 ? 'You do not have permission to do that.' : 'The server could not answer. Please try again.'
  throw new ApiError(response.status, problem.detail ?? fallback, problem.errors)
}
