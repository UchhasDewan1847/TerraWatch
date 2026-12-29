import type { PredictedHour } from '../api/types'

/** Round temperatures for the axis, from just below the lowest value to just above the highest. */
export function axisSteps(hours: PredictedHour[]): number[] {
  const low = Math.min(...hours.map((hour) => Math.min(hour.low, hour.yesterday)))
  const high = Math.max(...hours.map((hour) => Math.max(hour.high, hour.yesterday)))
  const step = high - low > 20 ? 10 : 5
  const steps: number[] = []
  for (let value = Math.floor(low / step) * step; steps.length < 2 || steps.at(-1)! < high; value += step) {
    steps.push(value)
  }
  return steps
}

/** How much smaller the error is than another one, such as "11% better". */
export function compareErrors(model: number, other: number): string {
  const percent = Math.round((1 - model / other) * 100)
  if (percent === 0) return 'about the same'
  return percent > 0 ? `${percent}% better` : `${-percent}% worse`
}
