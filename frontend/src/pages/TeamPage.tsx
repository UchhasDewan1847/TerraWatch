import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import type { FormEvent } from 'react'
import { request } from '../api/client'
import type { CreateUserInput, User } from '../api/types'
import { useAuth } from '../auth/auth'
import { ErrorMessage } from '../components/ErrorMessage'
import { companyRoles, roleNames } from '../lib/format'

export function TeamPage() {
  const isAdmin = useAuth().session?.user.role === 'COMPANY_ADMIN'
  const users = useQuery({ queryKey: ['users'], queryFn: () => request<User[]>('/users') })

  return (
    <main className="page">
      <h1>Team</h1>
      <ErrorMessage error={users.error} />
      <div className="split">
        <div className="table-wrap">
          <table>
            <thead>
              <tr>
                <th>Name</th>
                <th>Email</th>
                <th>Role</th>
              </tr>
            </thead>
            <tbody>
              {users.data?.map((user) => (
                <tr key={user.id}>
                  <td>{user.fullName}</td>
                  <td>{user.email}</td>
                  <td>{roleNames[user.role]}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
        {isAdmin && <AddUserForm />}
      </div>
    </main>
  )
}

function AddUserForm() {
  const queries = useQueryClient()
  const add = useMutation({
    mutationFn: (body: CreateUserInput) => request<User>('/users', { method: 'POST', body }),
    onSuccess: () => queries.invalidateQueries({ queryKey: ['users'] }),
  })

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const form = event.currentTarget
    add.mutate(Object.fromEntries(new FormData(form)) as unknown as CreateUserInput, { onSuccess: () => form.reset() })
  }

  return (
    <form onSubmit={submit} className="boxed">
      <h2>Add a person</h2>
      <label>
        Name
        <input name="fullName" autoComplete="off" maxLength={100} required />
      </label>
      <label>
        Email
        <input name="email" type="email" autoComplete="off" maxLength={254} required />
      </label>
      <label>
        Role
        <select name="role">
          {companyRoles.map((role) => (
            <option key={role} value={role}>
              {roleNames[role]}
            </option>
          ))}
        </select>
      </label>
      <label>
        First password
        <input name="password" type="password" autoComplete="new-password" minLength={10} required />
        <small>At least 10 characters. Share it with them privately.</small>
      </label>
      <ErrorMessage error={add.error} />
      <button disabled={add.isPending}>{add.isPending ? 'Adding…' : 'Add person'}</button>
    </form>
  )
}
