import { expect, test } from 'vitest'
import type { ChatMessage } from '../api/types'
import { merge, PAGE_SIZE, refresh } from './chat'

const message = (n: number): ChatMessage => ({
  id: String(n).padStart(4, '0'),
  clientId: String(n),
  userId: 1,
  userName: 'A',
  text: `m${n}`,
  sentAt: '2026-01-01T00:00:00Z',
})
const range = (from: number, to: number) => Array.from({ length: to - from + 1 }, (_, i) => message(from + i))

test('a message that arrives twice is shown once, and late ones go to their place', () => {
  expect(merge([message(1), message(3)], [message(3), message(2)])).toEqual(range(1, 3))
})

test('reloading keeps older messages that were already loaded', () => {
  expect(refresh(range(1, 60), range(12, 61))).toEqual(range(1, 61))
})

test('reloading after a long break leaves no hidden gap', () => {
  expect(refresh(range(1, 10), range(100, 99 + PAGE_SIZE))).toEqual(range(100, 99 + PAGE_SIZE))
})
