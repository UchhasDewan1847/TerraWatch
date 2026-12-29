import { expect, test } from 'vitest'
import type { HeatLevel } from '../api/types'
import { blockTime, siteEndTime, siteTime, toBlocks } from './heat'

const hour = (time: string, level: HeatLevel, heatIndexC: number) => ({
  hour: `2026-06-01T${time}:00Z`,
  level,
  heatIndexC,
  temperatureC: 30,
  humidity: 50,
})

test('joins neighbouring hours with the same level', () => {
  const blocks = toBlocks([hour('08:00', 'LOW', 25), hour('09:00', 'DANGER', 41), hour('10:00', 'DANGER', 44)])

  expect(blocks).toHaveLength(2)
  expect(blocks[1]).toMatchObject({ level: 'DANGER', peakC: 44, to: '2026-06-01T11:00:00.000Z' })
})

test('shows times where the site is, not where the reader is', () => {
  expect(siteTime('2026-06-01T06:00:00Z', 'Asia/Dhaka')).toBe('12:00')
  expect(siteTime('2026-06-01T06:00:00Z', 'Europe/Madrid')).toBe('08:00')
})

test('names the day when a period ends after midnight', () => {
  expect(siteEndTime('2026-06-01T06:00:00Z', '2026-06-01T10:00:00Z', 'Asia/Dhaka')).toBe('16:00')
  expect(siteEndTime('2026-06-01T15:00:00Z', '2026-06-01T20:00:00Z', 'Asia/Dhaka')).toMatch(/Tue.*2 Jun.*02:00/)
})

test('does not show a full day as 08:00–08:00', () => {
  const day = { from: '2026-06-01T02:00:00Z', to: '2026-06-02T02:00:00Z', level: 'LOW' as const, peakC: 20 }
  expect(blockTime(day, 'Asia/Dhaka')).toBe('All day')
})
