import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Fragment, useState } from 'react'
import { request } from '../api/client'
import type { Alert, AlertEvent, ChatUpdate, Page } from '../api/types'
import { useAuth } from '../auth/auth'
import { AlertChat } from '../components/AlertChat'
import { ErrorMessage } from '../components/ErrorMessage'
import { TeamMessage } from '../components/TeamMessage'
import { pollEvery, useActiveAlerts } from '../lib/alerts'
import { levelNames, siteEndTime, siteTime } from '../lib/heat'
import { useLive, useTopic } from '../live/live'
import { LiveStatus } from '../live/LiveStatus'

const closeReasons: Record<NonNullable<Alert['closeReason']>, string> = {
  CONFIRMED: 'Ended, confirmed',
  UNCONFIRMED: 'Ended, nobody confirmed',
  RISK_PASSED: 'Forecast improved',
  SITE_DELETED: 'Site deleted',
}

export function AlertsPage() {
  const { connected } = useLive()
  const [openChat, setOpenChat] = useState<number | null>(null)
  const active = useActiveAlerts()
  const past = useQuery({
    queryKey: ['alerts', 'past'],
    queryFn: () => request<Page<Alert>>('/alerts?active=false'),
    refetchInterval: connected ? 60_000 : 30_000,
  })

  return (
    <main className="page">
      <div className="heading">
        <h1>Heat alerts</h1>
        <LiveStatus />
      </div>
      <ErrorMessage error={active.error} />
      {active.isPending && <p className="muted">Loading…</p>}
      {/* Never claim this after an error: old data may miss an alert that has just opened */}
      {!active.error && active.data?.content.length === 0 && (
        <p className="empty">No active alerts. You will also get an email when one opens.</p>
      )}
      <ul className="alerts">
        {active.data?.content.map((alert) => (
          <ActiveAlert key={alert.id} alert={alert} />
        ))}
      </ul>
      {past.data && past.data.content.length > 0 && (
        <>
          <h2>Past alerts</h2>
          <div className="table-wrap">
            <table>
              <thead>
                <tr>
                  <th>Site</th>
                  <th>Started</th>
                  <th>Level</th>
                  <th>Result</th>
                  <th>Confirmed by</th>
                  <th>Chat</th>
                </tr>
              </thead>
              <tbody>
                {past.data.content.map((alert) => (
                  <Fragment key={alert.id}>
                    <tr>
                      <td>{alert.siteName}</td>
                      <td>{siteTime(alert.startsAt, alert.timezone, true)}</td>
                      <td>{levelNames[alert.level]}</td>
                      <td>{alert.closeReason && closeReasons[alert.closeReason]}</td>
                      <td>{alert.acknowledgedByName ?? 'Nobody'}</td>
                      <td>
                        <button
                          type="button"
                          className="link"
                          aria-expanded={openChat === alert.id}
                          onClick={() => setOpenChat(openChat === alert.id ? null : alert.id)}
                        >
                          {openChat === alert.id ? 'Hide' : 'Read'}
                        </button>
                      </td>
                    </tr>
                    {openChat === alert.id && (
                      <tr>
                        <td colSpan={6}>
                          <AlertChat alert={alert} />
                        </td>
                      </tr>
                    )}
                  </Fragment>
                ))}
              </tbody>
            </table>
          </div>
        </>
      )}
    </main>
  )
}

function ActiveAlert({ alert }: { alert: Alert }) {
  const queries = useQueryClient()
  const me = useAuth().session?.user.id
  const [open, setOpen] = useState(false)
  const [messageOpen, setMessageOpen] = useState(false)
  const [chatOpen, setChatOpen] = useState(false)
  const [unread, setUnread] = useState(0)
  useTopic<ChatUpdate>(`/topic/alerts/${alert.id}/chat`, ({ message }) => {
    if (message && message.userId !== me && !chatOpen) setUnread((count) => count + 1)
  })
  const confirm = useMutation({
    // Sends the level on screen, so the server can refuse if the risk has risen since
    mutationFn: () => request<Alert>(`/alerts/${alert.id}/acknowledge`, { method: 'POST', body: { level: alert.level } }),
    onSettled: () => queries.invalidateQueries({ queryKey: ['alerts'] }),
  })
  const confirmed = alert.state === 'ACKNOWLEDGED'

  return (
    <li className={confirmed ? 'confirmed' : undefined}>
      <div className="alert-main">
        <h2>{alert.siteName}</h2>
        <p>
          <span className={`level ${alert.level}`}>{levelNames[alert.level]}</span> Feels like up to{' '}
          {Math.round(alert.peakHeatIndexC)} °C in the shade
        </p>
        <p>
          Avoid heavy work from <strong>{siteTime(alert.startsAt, alert.timezone, true)}</strong> to{' '}
          <strong>{siteEndTime(alert.startsAt, alert.endsAt, alert.timezone)}</strong>{' '}
          <span className="muted">({alert.timezone.replace('_', ' ')} time)</span>
        </p>
        <ErrorMessage error={confirm.error} />
        <div className="links">
          <button
            type="button"
            className="link"
            aria-expanded={chatOpen}
            onClick={() => {
              setChatOpen(!chatOpen)
              setUnread(0)
            }}
          >
            {chatOpen ? 'Hide chat' : 'Open chat'}
            {unread > 0 && (
              <span className="badge">
                {unread}
                <span className="visually-hidden"> new</span>
              </span>
            )}
          </button>
          <button type="button" className="link" aria-expanded={messageOpen} onClick={() => setMessageOpen(!messageOpen)}>
            {messageOpen ? 'Hide message' : 'Message for the team'}
          </button>
          <button type="button" className="link" aria-expanded={open} onClick={() => setOpen(!open)}>
            {open ? 'Hide history' : 'Show history'}
          </button>
        </div>
        {messageOpen && <TeamMessage alert={alert} />}
        {open && <History alert={alert} />}
        {chatOpen && <AlertChat alert={alert} />}
      </div>
      {confirmed ? (
        <p className="confirmed-by">
          Confirmed by <strong>{alert.acknowledgedByName}</strong>
        </p>
      ) : (
        <div className="confirm">
          <button type="button" disabled={confirm.isPending} onClick={() => confirm.mutate()}>
            {confirm.isPending ? 'Confirming…' : 'I have seen this'}
          </button>
          <p className="muted">
            {alert.state === 'OPEN' && 'Nobody has been told. Add a contact to this site.'}
            {alert.state === 'NOTIFIED' && 'Waiting for the first contact'}
            {alert.state === 'ESCALATED' && 'Escalated, still not confirmed'}
          </p>
        </div>
      )}
    </li>
  )
}

function History({ alert }: { alert: Alert }) {
  const { connected } = useLive()
  const events = useQuery({
    queryKey: ['alerts', alert.id, 'events'],
    queryFn: () => request<AlertEvent[]>(`/alerts/${alert.id}/events`),
    refetchInterval: pollEvery(connected),
  })
  return (
    <>
      <ErrorMessage error={events.error} />
      <ol className="history">
        {events.data?.map((event, index) => (
          <li key={index}>
            <time dateTime={event.createdAt}>{siteTime(event.createdAt, alert.timezone)}</time> {describe(event)}
          </li>
        ))}
      </ol>
    </>
  )
}

function describe({ type, userName }: AlertEvent) {
  switch (type) {
    case 'OPENED':
      return 'Alert opened'
    case 'LEVEL_RAISED':
      return 'Risk rose, so everyone is told again'
    case 'NOTIFIED':
      return `${userName} was told`
    case 'ESCALATED':
      return `No answer, so ${userName} was told`
    case 'NOBODY_LEFT':
      return 'No more contacts to tell'
    case 'ACKNOWLEDGED':
      return `${userName} confirmed`
    case 'CLOSED':
      return 'Alert closed'
  }
}
