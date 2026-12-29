import { useQuery, useQueryClient } from '@tanstack/react-query'
import type { Map as LeafletMap } from 'leaflet'
import { useEffect, useRef, useState } from 'react'
import { CircleMarker, Marker, Popup, useMap } from 'react-leaflet'
import { request } from '../api/client'
import type { Earthquake, EarthquakeUpdate, Page, Site } from '../api/types'
import { useAuth } from '../auth/auth'
import { BaseMap } from '../components/BaseMap'
import { ErrorMessage } from '../components/ErrorMessage'
import { formatMagnitude, magnitudeBands, magnitudeColor, timeAgo } from '../lib/format'
import { siteIcon } from '../lib/siteIcon'
import { useTopic } from '../live/live'
import { LiveStatus } from '../live/LiveStatus'

const HOUR = 3_600_000

export function MapPage() {
  const { session } = useAuth()
  const [hours, setHours] = useState(24)
  const [minMagnitude, setMinMagnitude] = useState('2.5')
  const [selected, setSelected] = useState<number | null>(null)
  const [map, setMap] = useState<LeafletMap | null>(null)
  const [news, setNews] = useState<Earthquake | null>(null)
  const reload = useRef<number | undefined>(undefined)
  const queries = useQueryClient()

  const quakes = useQuery({
    queryKey: ['earthquakes', hours, minMagnitude],
    queryFn: () => {
      const filters = new URLSearchParams({ size: '100', from: new Date(Date.now() - hours * HOUR).toISOString() })
      if (minMagnitude) filters.set('minMagnitude', minMagnitude)
      return request<Page<Earthquake>>(`/earthquakes?${filters}`)
    },
    refetchInterval: 60_000,
  })
  const sites = useQuery({
    queryKey: ['sites'],
    queryFn: () => request<Site[]>('/sites'),
    enabled: Boolean(session),
  })

  useTopic<EarthquakeUpdate>('/topic/earthquakes', ({ earthquake, news }) => {
    if (news && (earthquake.magnitude ?? 0) >= Number(minMagnitude)) setNews(earthquake)
    // Many can arrive at once, so load the list one time for all of them
    window.clearTimeout(reload.current)
    reload.current = window.setTimeout(() => void queries.invalidateQueries({ queryKey: ['earthquakes'] }), 500)
  })
  useEffect(() => () => window.clearTimeout(reload.current), [])

  const list = quakes.data?.content ?? []
  const total = quakes.data?.page.totalElements ?? 0

  function select(quake: Earthquake) {
    setSelected(quake.id)
    map?.flyTo([quake.latitude, quake.longitude], Math.max(map.getZoom(), 5), { duration: 0.8 })
  }

  return (
    <main className="map-page">
      <section className="panel" aria-label="Earthquakes">
        <div className="heading">
          <h1>Recent earthquakes</h1>
          <LiveStatus />
        </div>
        <div className="filters">
          <label>
            Period
            <select value={hours} onChange={(event) => setHours(Number(event.target.value))}>
              <option value={24}>Last 24 hours</option>
              <option value={24 * 7}>Last 7 days</option>
              <option value={24 * 30}>Last 30 days</option>
            </select>
          </label>
          <label>
            Magnitude
            <select value={minMagnitude} onChange={(event) => setMinMagnitude(event.target.value)}>
              <option value="">All</option>
              <option value="2.5">2.5 and above</option>
              <option value="4.5">4.5 and above</option>
              <option value="6">6 and above</option>
            </select>
          </label>
        </div>
        <ErrorMessage error={quakes.error} />
        <p className="muted" aria-live="polite">
          {quakes.isPending && 'Loading…'}
          {quakes.data &&
            (total > list.length ? `Showing the newest ${list.length} of ${total}` : `${total} found`)}
          {quakes.dataUpdatedAt > 0 &&
            `, checked at ${new Date(quakes.dataUpdatedAt).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' })}`}
        </p>
        <ol className="quakes">
          {list.map((quake) => (
            <li key={quake.id}>
              <button type="button" aria-pressed={quake.id === selected} onClick={() => select(quake)}>
                <span className="magnitude" style={{ borderColor: magnitudeColor(quake.magnitude) }}>
                  {formatMagnitude(quake.magnitude)}
                </span>
                <span>
                  {quake.place ?? 'Unknown place'}
                  <small>
                    {timeAgo(quake.occurredAt)}
                    {quake.depthKm !== null && `, ${Math.round(quake.depthKm)} km deep`}
                  </small>
                </span>
              </button>
            </li>
          ))}
        </ol>
      </section>
      <div className="map-area">
        <div className="news" role="status">
          {news && (
            <div>
              <p>
                <strong>New: magnitude {formatMagnitude(news.magnitude)}</strong>
                <br />
                {news.place ?? 'Unknown place'}, {timeAgo(news.occurredAt)}
              </p>
              <button
                type="button"
                onClick={() => {
                  select(news)
                  setNews(null)
                }}
              >
                Show
              </button>
              <button type="button" className="quiet" onClick={() => setNews(null)}>
                Close
              </button>
            </div>
          )}
        </div>
        <BaseMap center={[23, 60]} zoom={3}>
          <MapHandle onReady={setMap} />
          {[...list].reverse().map((quake) => (
            <CircleMarker
              key={quake.id}
              center={[quake.latitude, quake.longitude]}
              radius={Math.max(4, (quake.magnitude ?? 1) * 2.4)}
              pathOptions={{
                color: quake.id === selected ? '#0b2320' : '#ffffff',
                weight: quake.id === selected ? 3 : 1,
                fillColor: magnitudeColor(quake.magnitude),
                fillOpacity: 0.8,
              }}
              eventHandlers={{ click: () => setSelected(quake.id) }}
            >
              <Popup>
                <strong>Magnitude {formatMagnitude(quake.magnitude)}</strong>
                <br />
                {quake.place ?? 'Unknown place'}
                <br />
                {new Date(quake.occurredAt).toLocaleString()}
              </Popup>
            </CircleMarker>
          ))}
          {session &&
            sites.data?.map((site) => (
              <Marker key={site.id} position={[site.latitude, site.longitude]} icon={siteIcon} title={site.name}>
                <Popup>
                  <strong>{site.name}</strong>
                  <br />
                  Your work site
                </Popup>
              </Marker>
            ))}
        </BaseMap>
        <div className="legend">
          <strong>Magnitude</strong>
          {magnitudeBands.map((band) => (
            <span key={band.label}>
              <i style={{ background: band.color }} />
              {band.label}
            </span>
          ))}
          {session && (
            <span>
              <i className="site-pin" />
              Work site
            </span>
          )}
          <small>Data: USGS. Not an official warning service.</small>
        </div>
      </div>
    </main>
  )
}

function MapHandle({ onReady }: { onReady: (map: LeafletMap) => void }) {
  const map = useMap()
  useEffect(() => onReady(map), [map, onReady])
  return null
}
