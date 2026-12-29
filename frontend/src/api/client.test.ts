import { beforeEach, expect, test, vi } from 'vitest'
import { ApiError, onSessionEnded, request, setSession } from './client'
import type { Session } from './types'

const session = (accessToken: string) => ({ accessToken }) as Session
const json = (status: number, body: unknown) => new Response(JSON.stringify(body), { status })
const token = (init?: RequestInit) => (init?.headers as Record<string, string> | undefined)?.Authorization

let refreshes: number
let refreshWorks: boolean

beforeEach(() => {
  refreshes = 0
  refreshWorks = true
  setSession(session('old'))
  vi.stubGlobal('fetch', async (url: string, init?: RequestInit) => {
    if (url.endsWith('/auth/refresh')) {
      refreshes++
      return refreshWorks ? json(200, session('new')) : new Response('', { status: 401 })
    }
    if (url.endsWith('/invalid')) return json(400, { detail: 'Validation failure', errors: ['name: must not be blank'] })
    return token(init) === 'Bearer new' ? json(200, { ok: true }) : new Response('', { status: 401 })
  })
})

test('renews an expired token and repeats the request', async () => {
  await expect(request('/sites')).resolves.toEqual({ ok: true })
  expect(refreshes).toBe(1)
})

test('simultaneous requests share one renewal', async () => {
  await Promise.all([request('/sites'), request('/users'), request('/sites/1')])
  expect(refreshes).toBe(1)
})

test('reports when the session cannot be renewed', async () => {
  refreshWorks = false
  const ended = vi.fn()
  onSessionEnded(ended)
  await expect(request('/sites')).rejects.toMatchObject({ status: 401 })
  expect(ended).toHaveBeenCalledOnce()
})

test('keeps the reasons for a validation error', async () => {
  const error = await request('/invalid').catch((e: unknown) => e)
  expect(error).toBeInstanceOf(ApiError)
  expect((error as ApiError).errors).toEqual(['name: must not be blank'])
})
