import { Client, ReconnectionTimeMode, type StompSubscription } from '@stomp/stompjs'
import { useQueryClient } from '@tanstack/react-query'
import { useCallback, useEffect, useMemo, useRef, useState, type ReactNode } from 'react'
import { currentToken, renewToken } from '../api/client'
import { useAuth } from '../auth/auth'
import { LiveContext } from './live'

interface Followed {
  handlers: Set<(content: unknown) => void>
  subscription?: StompSubscription
}

/** The server closes a connection with this code when its access token has expired. */
const TOKEN_EXPIRED = 4001

/** Keeps one live connection for the whole page, and opens it again when it breaks. */
export function LiveProvider({ children }: { children: ReactNode }) {
  const { session } = useAuth()
  const queries = useQueryClient()
  const [connected, setConnected] = useState(false)
  const client = useRef<Client | null>(null)
  const topics = useRef(new Map<string, Followed>())
  // undefined: not known yet, null: a visitor
  const userId = session === undefined ? undefined : (session?.user.id ?? null)

  useEffect(() => {
    if (userId === undefined) return
    const followed = topics.current
    let needsNewToken = false
    const stomp = new Client({
      brokerURL: `${location.origin.replace(/^http/, 'ws')}/ws`,
      reconnectDelay: 1000,
      reconnectTimeMode: ReconnectionTimeMode.EXPONENTIAL,
      maxReconnectDelay: 30_000,
      beforeConnect: async () => {
        if (needsNewToken && userId !== null) {
          await renewToken().catch(() => {}) // the server is unreachable, so connecting fails too
          needsNewToken = false
        }
        const token = currentToken()
        stomp.connectHeaders = token ? { Authorization: `Bearer ${token}` } : {}
      },
      onConnect: () => {
        followed.forEach((topic, name) => subscribe(stomp, name, topic))
        setConnected(true)
        // Whatever happened before this moment was not received, so load it
        void queries.invalidateQueries({ predicate: ({ queryKey }) => liveData.has(queryKey[0]) })
      },
      onStompError: () => {
        needsNewToken = true
      },
      onWebSocketClose: (event) => {
        if (event.code === TOKEN_EXPIRED) needsNewToken = true
        followed.forEach((topic) => (topic.subscription = undefined))
        setConnected(false)
      },
    })
    client.current = stomp
    stomp.activate()
    return () => {
      client.current = null
      setConnected(false)
      followed.forEach((topic) => (topic.subscription = undefined))
      void stomp.deactivate()
    }
  }, [userId, queries])

  const follow = useCallback((name: string, handler: (content: unknown) => void) => {
    const topic: Followed = topics.current.get(name) ?? { handlers: new Set() }
    topics.current.set(name, topic)
    topic.handlers.add(handler)
    if (client.current?.connected && !topic.subscription) subscribe(client.current, name, topic)
    return () => {
      topic.handlers.delete(handler)
      if (topic.handlers.size > 0) return
      topics.current.delete(name)
      if (client.current?.connected) topic.subscription?.unsubscribe()
    }
  }, [])

  const send = useCallback((destination: string) => {
    if (client.current?.connected) client.current.publish({ destination })
  }, [])

  const live = useMemo(() => ({ connected, follow, send }), [connected, follow, send])
  return <LiveContext value={live}>{children}</LiveContext>
}

const liveData = new Set<unknown>(['alerts', 'earthquakes', 'chat'])

function subscribe(client: Client, name: string, topic: Followed) {
  topic.subscription = client.subscribe(name, ({ body }) => {
    const content: unknown = JSON.parse(body)
    topic.handlers.forEach((handler) => handler(content))
  })
}
