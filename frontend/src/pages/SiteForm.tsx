import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState, type FormEvent } from 'react'
import { Marker, useMapEvents } from 'react-leaflet'
import { request } from '../api/client'
import type { HeatLevel, Site, SiteInput, User } from '../api/types'
import { BaseMap } from '../components/BaseMap'
import { ErrorMessage } from '../components/ErrorMessage'
import { roleNames } from '../lib/format'
import { alertLevels, levelNames } from '../lib/heat'
import { siteIcon } from '../lib/siteIcon'

const browserZone = Intl.DateTimeFormat().resolvedOptions().timeZone
const zones = Intl.supportedValuesOf('timeZone')

export function SiteForm({ site, onDone }: { site: Site | null; onDone: () => void }) {
  const queries = useQueryClient()
  const [name, setName] = useState(site?.name ?? '')
  const [latitude, setLatitude] = useState(site ? String(site.latitude) : '')
  const [longitude, setLongitude] = useState(site ? String(site.longitude) : '')
  const [timezone, setTimezone] = useState(site?.timezone ?? browserZone)
  const [alertLevel, setAlertLevel] = useState<HeatLevel>(site?.alertLevel ?? 'DANGER')
  const [contactIds, setContactIds] = useState(site?.contacts.map((contact) => contact.id) ?? [])

  const users = useQuery({ queryKey: ['users'], queryFn: () => request<User[]>('/users') })
  const save = useMutation({
    mutationFn: (body: SiteInput) =>
      request<Site>(site ? `/sites/${site.id}` : '/sites', { method: site ? 'PUT' : 'POST', body }),
    onSuccess: async () => {
      await queries.invalidateQueries({ queryKey: ['sites'] })
      onDone()
    },
  })

  function submit(event: FormEvent) {
    event.preventDefault()
    save.mutate({ name, latitude: Number(latitude), longitude: Number(longitude), timezone, alertLevel, contactIds })
  }

  function pick(lat: number, lng: number) {
    setLatitude(lat.toFixed(5))
    setLongitude(lng.toFixed(5))
  }

  function move(index: number, by: number) {
    const next = [...contactIds]
    const [moved] = next.splice(index, 1)
    next.splice(index + by, 0, moved)
    setContactIds(next)
  }

  const hasPoint = latitude !== '' && longitude !== '' && Number.isFinite(+latitude) && Number.isFinite(+longitude)
  const available = users.data?.filter((user) => !contactIds.includes(user.id)) ?? []
  const nameOf = (id: number) => users.data?.find((user) => user.id === id)?.fullName ?? 'Loading…'

  return (
    <main className="page">
      <h1>{site ? `Edit ${site.name}` : 'Add a site'}</h1>
      <form onSubmit={submit} className="split">
        <div className="fields">
          <label>
            Site name
            <input value={name} onChange={(event) => setName(event.target.value)} maxLength={100} required />
          </label>
          <div className="pair">
            <label>
              Latitude
              <input
                type="number"
                step="any"
                min={-90}
                max={90}
                value={latitude}
                onChange={(event) => setLatitude(event.target.value)}
                required
              />
            </label>
            <label>
              Longitude
              <input
                type="number"
                step="any"
                min={-180}
                max={180}
                value={longitude}
                onChange={(event) => setLongitude(event.target.value)}
                required
              />
            </label>
          </div>
          <label>
            Time zone
            <select value={timezone} onChange={(event) => setTimezone(event.target.value)}>
              {!zones.includes(timezone) && <option>{timezone}</option>}
              {zones.map((zone) => (
                <option key={zone}>{zone}</option>
              ))}
            </select>
          </label>
          <label>
            Alert when the heat reaches
            <select value={alertLevel} onChange={(event) => setAlertLevel(event.target.value as HeatLevel)}>
              {alertLevels.map(({ level, feelsLike }) => (
                <option key={level} value={level}>
                  {levelNames[level]} (feels like {feelsLike} °C)
                </option>
              ))}
            </select>
            <small>Choose a lower level for heavy work in full sun, which feels hotter than the forecast.</small>
          </label>
          <fieldset>
            <legend>Who gets the alert</legend>
            <p className="muted">The first person is notified first. If they do not respond, the next one is.</p>
            <ErrorMessage error={users.error} />
            <ol className="order">
              {contactIds.map((id, index) => (
                <li key={id}>
                  <span>{nameOf(id)}</span>
                  <button
                    type="button"
                    className="quiet"
                    disabled={index === 0}
                    onClick={() => move(index, -1)}
                    aria-label={`Move ${nameOf(id)} up`}
                  >
                    ↑
                  </button>
                  <button
                    type="button"
                    className="quiet"
                    disabled={index === contactIds.length - 1}
                    onClick={() => move(index, 1)}
                    aria-label={`Move ${nameOf(id)} down`}
                  >
                    ↓
                  </button>
                  <button
                    type="button"
                    className="quiet danger"
                    onClick={() => setContactIds(contactIds.filter((other) => other !== id))}
                    aria-label={`Remove ${nameOf(id)}`}
                  >
                    Remove
                  </button>
                </li>
              ))}
            </ol>
            {available.length > 0 && contactIds.length < 10 && (
              <select
                aria-label="Add a contact"
                value=""
                onChange={(event) => setContactIds([...contactIds, Number(event.target.value)])}
              >
                <option value="" disabled>
                  Add a contact…
                </option>
                {available.map((user) => (
                  <option key={user.id} value={user.id}>
                    {user.fullName} ({roleNames[user.role]})
                  </option>
                ))}
              </select>
            )}
          </fieldset>
          <ErrorMessage error={save.error} />
          <div className="actions">
            <button disabled={save.isPending}>{save.isPending ? 'Saving…' : 'Save site'}</button>
            <button type="button" className="quiet" onClick={onDone}>
              Cancel
            </button>
          </div>
        </div>
        <div className="picker">
          <p className="muted">Click the map to set the location.</p>
          <BaseMap center={site ? [site.latitude, site.longitude] : [23.8, 90.4]} zoom={site ? 9 : 6}>
            <ClickToPick onPick={pick} />
            {hasPoint && <Marker position={[+latitude, +longitude]} icon={siteIcon} />}
          </BaseMap>
        </div>
      </form>
    </main>
  )
}

function ClickToPick({ onPick }: { onPick: (latitude: number, longitude: number) => void }) {
  useMapEvents({
    click: (event) => {
      // Maps repeat sideways, so bring the longitude back into range
      const point = event.latlng.wrap()
      onPick(point.lat, point.lng)
    },
  })
  return null
}
