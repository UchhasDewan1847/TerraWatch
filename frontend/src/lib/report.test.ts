import { expect, test } from 'vitest'
import type { SiteReport } from '../api/types'
import { count, duration, monthName, sitesWithGaps } from './report'

const site = (siteName: string, knownHours: number) => ({ siteName, knownHours }) as SiteReport

test('shows a duration the way people say it', () => {
  expect([null, 0.4, 59.6, 90, 120].map(duration)).toEqual(['–', '0 min', '1 h', '1 h 30 min', '2 h'])
})

test('names the month', () => {
  expect(monthName('2024-05')).toBe('May 2024')
})

test('uses the right word for one and many', () => {
  expect([count(1, 'incident'), count(0, 'incident')]).toEqual(['1 incident', '0 incidents'])
})

test('finds sites with missing weather', () => {
  const sites = [site('Complete', 744), site('Gaps', 300)]
  expect(sitesWithGaps(sites, '2024-05')).toEqual([sites[1]])
})

test('does not call the rest of the current month missing', () => {
  expect(sitesWithGaps([site('A', 230)], '2024-05', new Date('2024-05-11T00:00:00Z'))).toEqual([])
})
