import { useQuery } from '@tanstack/react-query'
import { Link, useParams } from 'react-router'
import { request } from '../api/client'
import type { Prediction, Site } from '../api/types'
import { ErrorMessage } from '../components/ErrorMessage'
import { PredictionChart } from '../components/PredictionChart'
import { siteTime } from '../lib/heat'
import { compareErrors } from '../lib/prediction'

export function PredictionPage() {
  const { id } = useParams()
  const site = useQuery({ queryKey: ['sites', id], queryFn: () => request<Site>(`/sites/${id}`) })
  const prediction = useQuery({
    queryKey: ['prediction', id],
    queryFn: () => request<Prediction>(`/sites/${id}/prediction`),
  })
  const { hours = [], problem, test, real } = prediction.data ?? {}

  return (
    <main className="page">
      <p>
        <Link to="/sites">Back to sites</Link>
      </p>
      <h1>Temperature prediction{site.data && ` for ${site.data.name}`}</h1>
      <p className="warning">
        This is an experiment. Do not plan work with it. Alerts use the forecast of the weather service.
      </p>
      <ErrorMessage error={site.error ?? prediction.error} />
      {prediction.isPending && <p className="muted">Loading…</p>}
      {prediction.data && hours.length === 0 && (
        <p className="empty">
          {problem ?? 'There is no prediction yet. It needs past weather, which is loaded after a site is added.'}
        </p>
      )}
      {site.data && hours.length > 0 && test && (
        <>
          <section className="boxed">
            <h2>24 hours from {siteTime(hours[0].time, site.data.timezone, true)}</h2>
            <p className="muted">
              Our own small model learned from the past temperatures of this place. It starts where the known weather
              ends. Times are local.
            </p>
            <PredictionChart hours={hours} timezone={site.data.timezone} />
            <details>
              <summary>Show as a table</summary>
              <div className="table-wrap">
                <table>
                  <thead>
                    <tr>
                      <th>Hour</th>
                      <th>Prediction</th>
                      <th>Range</th>
                      <th>Day before</th>
                    </tr>
                  </thead>
                  <tbody>
                    {hours.map((hour) => (
                      <tr key={hour.time}>
                        <td>{siteTime(hour.time, site.data.timezone, true)}</td>
                        <td>{hour.temperature.toFixed(1)} °C</td>
                        <td>
                          {hour.low.toFixed(1)} to {hour.high.toFixed(1)} °C
                        </td>
                        <td>{hour.yesterday.toFixed(1)} °C</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </details>
          </section>
          <section className="boxed">
            <h2>Is the model any good?</h2>
            <p className="muted">
              Only if it beats simple guesses. Tested on {test.days} days that it had not seen.
            </p>
            <div className="table-wrap">
              <table>
                <thead>
                  <tr>
                    <th>Method</th>
                    <th>Average error</th>
                    <th>The model is</th>
                  </tr>
                </thead>
                <tbody>
                  <tr>
                    <td>Our model</td>
                    <td>{test.model.toFixed(2)} °C</td>
                    <td />
                  </tr>
                  <tr>
                    <td>“Like the day before”</td>
                    <td>{test.yesterday.toFixed(2)} °C</td>
                    <td>{compareErrors(test.model, test.yesterday)}</td>
                  </tr>
                  <tr>
                    <td>“As usual at this time of the year”</td>
                    <td>{test.usual.toFixed(2)} °C</td>
                    <td>{compareErrors(test.model, test.usual)}</td>
                  </tr>
                </tbody>
              </table>
            </div>
            <p>The real temperature was inside the range in {Math.round(test.insideRange * 100)}% of the hours. The goal is 80%.</p>
            <p>
              {real
                ? `In the last 30 days: average error ${real.model.toFixed(2)} °C, and ${real.yesterday.toFixed(2)} °C for “like the day before” (${real.hours} hours).`
                : 'Real predictions are scored as soon as the weather of the predicted hours is known.'}
            </p>
          </section>
        </>
      )}
    </main>
  )
}
