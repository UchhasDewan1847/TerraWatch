import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { Link } from 'react-router'
import { request } from '../api/client'
import type { Report } from '../api/types'
import { ErrorMessage } from '../components/ErrorMessage'
import { timeAgo } from '../lib/format'
import { count, duration, monthName, sitesWithGaps, sum } from '../lib/report'

export function ReportsPage() {
  const [chosen, setChosen] = useState<string | null>(null)
  const months = useQuery({ queryKey: ['reports'], queryFn: () => request<string[]>('/reports') })
  const month = chosen ?? months.data?.[0]
  const report = useQuery({
    queryKey: ['reports', month],
    queryFn: () => request<Report>(`/reports/${month}`),
    enabled: Boolean(month),
    placeholderData: keepPreviousData,
  })

  return (
    <main className="page">
      <div className="heading">
        <h1>Safety report</h1>
        {month && (
          <label className="inline">
            Month
            <select value={month} onChange={(event) => setChosen(event.target.value)}>
              {months.data?.map((value) => (
                <option key={value} value={value}>
                  {monthName(value)}
                </option>
              ))}
            </select>
          </label>
        )}
      </div>
      <ErrorMessage error={months.error ?? report.error} />
      {months.isPending && <p className="muted">Loading…</p>}
      {months.data?.length === 0 && (
        <p className="empty">
          No reports yet. They are calculated every night, and also after you <Link to="/import">import incidents</Link>.
        </p>
      )}
      {report.data && <ReportTable report={report.data} />}
    </main>
  )
}

function ReportTable({ report: { month, calculatedAt, sites } }: { report: Report }) {
  const incidents = sum(sites, (site) => site.incidents)
  const inHeat = sum(sites, (site) => site.incidentsInHeat)
  const unconfirmed = sum(sites, (site) => site.unconfirmed)
  const gaps = sitesWithGaps(sites, month)

  return (
    <>
      <p className="summary">
        {incidents === 0
          ? 'No incidents were recorded.'
          : `${count(incidents, 'incident')}, ${inHeat} of them in heat at or above the site’s alert level.`}{' '}
        {unconfirmed > 0 && `${count(unconfirmed, 'alert')} ended without anyone confirming.`}
      </p>
      {gaps.length > 0 && (
        <p className="warning">
          Weather is incomplete for {gaps.map((site) => site.siteName).join(', ')}, so the real numbers may be higher.
        </p>
      )}
      <div className="table-wrap">
        <table className="numbers">
          <thead>
            <tr>
              <th>Site</th>
              <th>Hours of heat</th>
              <th>Hottest</th>
              <th>Alerts</th>
              <th>Not confirmed</th>
              <th>Time to confirm</th>
              <th>Incidents</th>
              <th>In heat</th>
              <th>Lost days</th>
            </tr>
          </thead>
          <tbody>
            {sites.map((site) => (
              <tr key={site.siteId}>
                <th scope="row">{site.siteName}</th>
                <td>{site.knownHours > 0 ? site.hotHours : '–'}</td>
                <td>{site.hottestC === null ? '–' : `${Math.round(site.hottestC)} °C`}</td>
                <td>{site.alerts}</td>
                <td>{site.unconfirmed}</td>
                <td>{duration(site.avgMinutesToConfirm)}</td>
                <td>{site.incidents}</td>
                <td>{site.incidentsInHeat}</td>
                <td>{site.lostDays}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
      <p className="note">
        Calculated {timeAgo(calculatedAt)}. Heat means the “feels like” temperature reached the site’s current alert
        level. It is estimated from weather data for the shade, so it cannot show the heat inside a building. An incident
        during heat was not necessarily caused by it.
      </p>
    </>
  )
}
