import { createContext, useContext, useEffect, useEffectEvent } from 'react'

export interface Live {
  connected: boolean
  /** Returns a function that stops following. */
  follow: (topic: string, handler: (content: unknown) => void) => () => void
  /** Does nothing without a connection, so only use it for things that may get lost. */
  send: (destination: string) => void
}

export const LiveContext = createContext<Live | null>(null)

export function useLive(): Live {
  const live = useContext(LiveContext)
  if (!live) throw new Error('useLive must be used inside LiveProvider')
  return live
}

/** Calls the handler for every message, as long as the component is on screen. */
export function useTopic<T>(topic: string | null, handler: (content: T) => void) {
  const { follow } = useLive()
  const handle = useEffectEvent((content: unknown) => handler(content as T))
  useEffect(() => (topic ? follow(topic, (content) => handle(content)) : undefined), [topic, follow])
}
