import type { HeatLevel, HourlyRisk } from '../api/types'

export const levelNames: Record<HeatLevel, string> = {
  LOW: 'Low',
  CAUTION: 'Caution',
  EXTREME_CAUTION: 'Extreme caution',
  DANGER: 'Danger',
  EXTREME_DANGER: 'Extreme danger',
}

/** The official limits are in Fahrenheit: 80, 90, 103 and 125. */
export const alertLevels: { level: HeatLevel; feelsLike: number }[] = [
  { level: 'CAUTION', feelsLike: 27 },
  { level: 'EXTREME_CAUTION', feelsLike: 32 },
  { level: 'DANGER', feelsLike: 39 },
  { level: 'EXTREME_DANGER', feelsLike: 52 },
]

export interface HeatBlock {
  from: string
  to: string
  level: HeatLevel
  peakC: number
}

/** Joins neighbouring hours with the same level, so people read periods, not 24 rows. */
export function toBlocks(hours: HourlyRisk[]): HeatBlock[] {
  const blocks: HeatBlock[] = []
  for (const { hour, level, heatIndexC } of hours) {
    const end = new Date(new Date(hour).getTime() + 3_600_000).toISOString()
    const last = blocks.at(-1)
    if (last?.level === level) {
      last.to = end
      last.peakC = Math.max(last.peakC, heatIndexC)
    } else {
      blocks.push({ from: hour, to: end, level, peakC: heatIndexC })
    }
  }
  return blocks
}

export function siteTime(iso: string, timezone: string, withDay = false) {
  return new Intl.DateTimeFormat('en-GB', {
    timeZone: timezone,
    hour: '2-digit',
    minute: '2-digit',
    ...(withDay && { weekday: 'short', day: 'numeric', month: 'short' }),
  }).format(new Date(iso))
}

/** Adds the day to the end time when it is not the day the period started. */
export function siteEndTime(from: string, to: string, timezone: string) {
  const day = (iso: string) => new Date(iso).toLocaleDateString('en-GB', { timeZone: timezone })
  return siteTime(to, timezone, day(from) !== day(to))
}

export function blockTime({ from, to }: HeatBlock, timezone: string) {
  const start = siteTime(from, timezone)
  const end = siteTime(to, timezone)
  return start === end ? 'All day' : `${start}–${end}`
}
