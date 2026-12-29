import type { ChatMessage } from '../api/types'

export const PAGE_SIZE = 50

/** Joins two lists into one without repeats. Ids grow over time, so they give the order. */
export function merge(known: ChatMessage[], added: ChatMessage[]): ChatMessage[] {
  const byId = new Map([...known, ...added].map((message) => [message.id, message]))
  return [...byId.values()].sort((a, b) => (a.id < b.id ? -1 : 1))
}

/**
 * Adds a freshly loaded newest page. If we were away so long that it does not reach back
 * to what we know, there is a gap, so we start again from the new page.
 */
export function refresh(known: ChatMessage[], newest: ChatMessage[]): ChatMessage[] {
  const reachesBack = newest.length < PAGE_SIZE || newest.some(({ id }) => known.some((message) => message.id === id))
  return reachesBack ? merge(known, newest) : newest
}
