import type { SiteReport } from '../api/types'

export function monthName(month: string) {
  return new Intl.DateTimeFormat('en-GB', { month: 'long', year: 'numeric', timeZone: 'UTC' }).format(
    new Date(`${month}-01T00:00:00Z`),
  )
}

export function duration(minutes: number | null) {
  if (minutes === null) return '–'
  const rounded = Math.round(minutes)
  if (rounded < 60) return `${rounded} min`
  return rounded % 60 === 0 ? `${rounded / 60} h` : `${Math.floor(rounded / 60)} h ${rounded % 60} min`
}

/** Hours in the month so far. Daylight saving can make this wrong by one hour. */
function hoursInMonth(month: string, now: Date) {
  const [year, number] = month.split('-').map(Number)
  const start = Date.UTC(year, number - 1, 1)
  return (Math.min(Date.UTC(year, number, 1), now.getTime()) - start) / 3_600_000
}

/** Sites with less than 90% of their weather. Their low numbers may only mean missing data. */
export function sitesWithGaps(sites: SiteReport[], month: string, now = new Date()) {
  return sites.filter((site) => site.knownHours < hoursInMonth(month, now) * 0.9)
}

export function sum(sites: SiteReport[], pick: (site: SiteReport) => number) {
  return sites.reduce((total, site) => total + pick(site), 0)
}

export function count(number: number, one: string, many = `${one}s`) {
  return `${number} ${number === 1 ? one : many}`
}
