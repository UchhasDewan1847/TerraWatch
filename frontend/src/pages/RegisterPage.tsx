import { useMutation } from '@tanstack/react-query'
import type { FormEvent } from 'react'
import { Link, Navigate } from 'react-router'
import { request } from '../api/client'
import type { RegisterInput, Session } from '../api/types'
import { useAuth } from '../auth/auth'
import { ErrorMessage } from '../components/ErrorMessage'

const countryNames = new Intl.DisplayNames(['en'], { type: 'region' })
const countries = (
  'BD AT BE BG HR CY CZ DK EE FI FR DE GR HU IS IE IT LV LT LU MT NL NO PL PT RO SK SI ES SE CH GB IN PK LK NP'
).split(' ')

export function RegisterPage() {
  const { session, signIn } = useAuth()
  const register = useMutation({
    mutationFn: (body: RegisterInput) => request<Session>('/auth/register', { method: 'POST', body }),
    onSuccess: signIn,
  })

  if (session) return <Navigate to="/sites" replace />

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    register.mutate(Object.fromEntries(new FormData(event.currentTarget)) as unknown as RegisterInput)
  }

  return (
    <main className="page narrow">
      <h1>Register your company</h1>
      <p className="muted">You become the company admin. You can add your team afterwards.</p>
      <form onSubmit={submit}>
        <label>
          Company name
          <input name="companyName" autoComplete="organization" maxLength={100} required />
        </label>
        <label>
          Country
          <select name="country" autoComplete="country">
            {countries.map((code) => (
              <option key={code} value={code}>
                {countryNames.of(code)}
              </option>
            ))}
          </select>
        </label>
        <label>
          Your name
          <input name="fullName" autoComplete="name" maxLength={100} required />
        </label>
        <label>
          Email
          <input name="email" type="email" autoComplete="username" maxLength={254} required />
        </label>
        <label>
          Password
          <input name="password" type="password" autoComplete="new-password" minLength={10} required />
          <small>At least 10 characters</small>
        </label>
        <ErrorMessage error={register.error} />
        <button disabled={register.isPending}>{register.isPending ? 'Creating…' : 'Create account'}</button>
      </form>
      <p>
        Already registered? <Link to="/login">Sign in</Link>
      </p>
    </main>
  )
}
