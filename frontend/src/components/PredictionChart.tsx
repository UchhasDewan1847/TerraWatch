import { useEffect, useRef, useState } from 'react'
import type { PredictedHour } from '../api/types'
import { siteTime } from '../lib/heat'
import { axisSteps } from '../lib/prediction'

const HEIGHT = 280
const EDGE = { top: 12, right: 12, bottom: 28, left: 44 }

export function PredictionChart({ hours, timezone }: { hours: PredictedHour[]; timezone: string }) {
  const box = useRef<HTMLDivElement>(null)
  const [width, setWidth] = useState(600)
  const [selected, setSelected] = useState<number | null>(null)

  // Drawn at the real width, so the text stays readable on a phone
  useEffect(() => {
    const observer = new ResizeObserver(([entry]) => setWidth(entry.contentRect.width))
    observer.observe(box.current!)
    return () => observer.disconnect()
  }, [])

  const steps = axisSteps(hours)
  const [min, max] = [steps[0], steps.at(-1)!]
  const x = (index: number) => EDGE.left + (index / (hours.length - 1)) * (width - EDGE.left - EDGE.right)
  const y = (value: number) => HEIGHT - EDGE.bottom - ((value - min) / (max - min)) * (HEIGHT - EDGE.top - EDGE.bottom)
  const line = (key: 'temperature' | 'yesterday' | 'low' | 'high') =>
    hours.map((hour, index) => `${x(index).toFixed(1)},${y(hour[key]).toFixed(1)}`)
  const every = width < 500 ? 6 : 3
  const hour = selected === null ? null : hours[selected]

  function select(clientX: number) {
    const left = box.current!.getBoundingClientRect().left
    const share = (clientX - left - EDGE.left) / (width - EDGE.left - EDGE.right)
    setSelected(Math.min(hours.length - 1, Math.max(0, Math.round(share * (hours.length - 1)))))
  }

  return (
    <figure className="chart">
      <figcaption>
        <span className="key predicted">Prediction</span>
        <span className="key range">Range for 8 of 10 hours</span>
        <span className="key yesterday">Same hour the day before</span>
      </figcaption>
      <div
        ref={box}
        tabIndex={0}
        role="group"
        aria-label="Predicted temperature by hour. Use the arrow keys to read single hours, or open the table below."
        onPointerMove={(event) => select(event.clientX)}
        onPointerDown={(event) => select(event.clientX)}
        onPointerLeave={() => setSelected(null)}
        onBlur={() => setSelected(null)}
        onKeyDown={(event) => {
          const step = { ArrowLeft: -1, ArrowRight: 1 }[event.key]
          if (!step) return
          event.preventDefault()
          setSelected((old) => (old === null ? 0 : Math.min(hours.length - 1, Math.max(0, old + step))))
        }}
      >
        <svg width={width} height={HEIGHT} aria-hidden="true">
          {steps.map((step) => (
            <g key={step}>
              <line className="grid" x1={EDGE.left} x2={width - EDGE.right} y1={y(step)} y2={y(step)} />
              <text x={EDGE.left - 8} y={y(step)} dy="0.32em" textAnchor="end">
                {step} °C
              </text>
            </g>
          ))}
          {hours.map(
            ({ time }, index) =>
              index % every === 0 && (
                <text key={time} x={x(index)} y={HEIGHT - 8} textAnchor="middle">
                  {siteTime(time, timezone)}
                </text>
              ),
          )}
          <polygon className="range" points={[...line('high'), ...line('low').reverse()].join(' ')} />
          <polyline className="yesterday" points={line('yesterday').join(' ')} />
          <polyline className="predicted" points={line('temperature').join(' ')} />
          {hour && (
            <>
              <line className="cursor" x1={x(selected!)} x2={x(selected!)} y1={EDGE.top} y2={HEIGHT - EDGE.bottom} />
              <circle className="yesterday" cx={x(selected!)} cy={y(hour.yesterday)} r="4" />
              <circle className="predicted" cx={x(selected!)} cy={y(hour.temperature)} r="4.5" />
            </>
          )}
        </svg>
        {hour && (
          <div
            className="tooltip"
            role="status"
            style={selected! < hours.length / 2 ? { left: x(selected!) + 10 } : { right: width - x(selected!) + 10 }}
          >
            <strong>{siteTime(hour.time, timezone, true)}</strong>
            <span>Prediction {hour.temperature.toFixed(1)} °C</span>
            <span>
              Range {hour.low.toFixed(1)} to {hour.high.toFixed(1)} °C
            </span>
            <span>Day before {hour.yesterday.toFixed(1)} °C</span>
          </div>
        )}
      </div>
    </figure>
  )
}
