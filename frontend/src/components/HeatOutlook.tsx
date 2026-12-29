import { useQuery } from '@tanstack/react-query'
import { request } from '../api/client'
import type { HourlyRisk, Site } from '../api/types'
import { blockTime, levelNames, toBlocks } from '../lib/heat'
import { ErrorMessage } from './ErrorMessage'

export function HeatOutlook({ site }: { site: Site }) {
  const risk = useQuery({
    // All sites share this one request. With one per site, a large company would reach the
    // request limit, and then even its alerts could not be loaded
    queryKey: ['sites', 'risk'],
    queryFn: () => request<Record<string, HourlyRisk[]>>('/sites/risk'),
    refetchInterval: ({ state }) => (Object.values(state.data ?? {}).some((hours) => hours.length === 0) ? 5_000 : 300_000),
  })
  const hours = risk.data && (risk.data[site.id] ?? [])

  return (
    <section aria-label={`Heat outlook for ${site.name}`} className="outlook">
      <h3>Heat in the next 24 hours</h3>
      <ErrorMessage error={risk.error} />
      {hours?.length === 0 && <p className="muted">Waiting for the first forecast…</p>}
      <ul>
        {toBlocks(hours ?? []).map((block) => (
          <li key={block.from}>
            <span className="time">{blockTime(block, site.timezone)}</span>
            <span className={`level ${block.level}`}>{levelNames[block.level]}</span>
            <span className="muted">up to {Math.round(block.peakC)} °C</span>
          </li>
        ))}
      </ul>
    </section>
  )
}
