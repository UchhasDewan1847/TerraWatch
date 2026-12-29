import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { Link, useNavigate } from 'react-router'
import { request } from '../api/client'
import type { Site } from '../api/types'
import { useCanManage } from '../auth/auth'
import { ErrorMessage } from '../components/ErrorMessage'
import { HeatOutlook } from '../components/HeatOutlook'
import { levelNames } from '../lib/heat'
import { SiteForm } from './SiteForm'

export function SitesPage() {
  const canManage = useCanManage()
  const queries = useQueryClient()
  const navigate = useNavigate()
  const [editing, setEditing] = useState<Site | 'new' | null>(null)
  const sites = useQuery({ queryKey: ['sites'], queryFn: () => request<Site[]>('/sites') })
  const remove = useMutation({
    mutationFn: (site: Site) => request<void>(`/sites/${site.id}`, { method: 'DELETE' }),
    onSuccess: () => queries.invalidateQueries({ queryKey: ['sites'] }),
  })

  const simulate = useMutation({
    mutationFn: (site: Site) => request<void>(`/demo/sites/${site.id}/heat`, { method: 'POST' }),
    onSuccess: () => navigate('/alerts'),
    onSettled: () => queries.invalidateQueries(),
  })

  if (editing) return <SiteForm site={editing === 'new' ? null : editing} onDone={() => setEditing(null)} />

  return (
    <main className="page">
      <div className="heading">
        <h1>Work sites</h1>
        {canManage && (
          <button type="button" onClick={() => setEditing('new')}>
            Add site
          </button>
        )}
      </div>
      <ErrorMessage error={sites.error ?? remove.error ?? simulate.error} />
      {sites.isPending && <p className="muted">Loading…</p>}
      {sites.data?.length === 0 && (
        <p className="empty">
          {canManage
            ? 'No sites yet. Add the first place where your people work.'
            : 'You are not a contact for any site yet. Ask your safety manager to add you.'}
        </p>
      )}
      <ul className="cards">
        {sites.data?.map((site) => (
          <li key={site.id}>
            <h2>{site.name}</h2>
            <p className="muted">
              {site.latitude.toFixed(3)}, {site.longitude.toFixed(3)} · {site.timezone.replace('_', ' ')}
            </p>
            <HeatOutlook site={site} />
            <p>
              <Link to={`/sites/${site.id}/prediction`}>
                Experimental prediction<span className="visually-hidden"> for {site.name}</span>
              </Link>
            </p>
            <h3>Alerts from {levelNames[site.alertLevel].toLowerCase()}, sent to</h3>
            {site.contacts.length > 0 ? (
              <ol className="contacts">
                {site.contacts.map((contact) => (
                  <li key={contact.id}>{contact.fullName}</li>
                ))}
              </ol>
            ) : (
              <p className="warning">Nobody would receive an alert for this site.</p>
            )}
            {canManage && (
              <div className="actions">
                <button type="button" className="quiet" onClick={() => setEditing(site)} aria-label={`Edit ${site.name}`}>
                  Edit
                </button>
                <button
                  type="button"
                  className="quiet danger"
                  aria-label={`Delete ${site.name}`}
                  disabled={remove.isPending}
                  onClick={() => window.confirm(`Delete ${site.name}? This cannot be undone.`) && remove.mutate(site)}
                >
                  Delete
                </button>
                {import.meta.env.DEV && (
                  <button
                    type="button"
                    className="quiet"
                    aria-label={`Simulate heat at ${site.name}`}
                    disabled={simulate.isPending}
                    onClick={() => simulate.mutate(site)}
                  >
                    Simulate heat
                  </button>
                )}
              </div>
            )}
          </li>
        ))}
      </ul>
    </main>
  )
}
