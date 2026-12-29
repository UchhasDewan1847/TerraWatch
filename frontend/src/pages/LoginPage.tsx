import { useMutation } from '@tanstack/react-query'
import type { FormEvent } from 'react'
import { Link, Navigate, useLocation } from 'react-router'
import { request } from '../api/client'
import type { Session } from '../api/types'
import { useAuth } from '../auth/auth'
import { ErrorMessage } from '../components/ErrorMessage'

export function LoginPage() {
  const { session, signIn } = useAuth()
  const from = (useLocation().state as { from?: string } | null)?.from ?? '/sites'
  const login = useMutation({
    mutationFn: (body: { email: string; password: string }) => request<Session>('/auth/login', { method: 'POST', body }),
    onSuccess: signIn,
  })

  if (session) return <Navigate to={from} replace />

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const form = new FormData(event.currentTarget)
    login.mutate({ email: String(form.get('email')), password: String(form.get('password')) })
  }

  return (
    <main className="page narrow">
      <h1>Sign in</h1>
      <form onSubmit={submit}>
        <label>
          Email
          <input name="email" type="email" autoComplete="username" required />
        </label>
        <label>
          Password
          <input name="password" type="password" autoComplete="current-password" required />
        </label>
        <ErrorMessage error={login.error} />
        <button disabled={login.isPending}>{login.isPending ? 'Signing in…' : 'Sign in'}</button>
      </form>
      <p>
        New here? <Link to="/register">Register your company</Link>
      </p>
      {import.meta.env.DEV && (
        <p className="note">
          Demo accounts: <code>admin@demo.test</code>, <code>manager@demo.test</code> or{' '}
          <code>supervisor@demo.test</code>, all with the password <code>terrawatch-demo</code>
        </p>
      )}
    </main>
  )
}
