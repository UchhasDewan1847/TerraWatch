import { useLive } from './live'

export function LiveStatus() {
  const { connected } = useLive()
  return (
    <span className={connected ? 'live on' : 'live'} role="status">
      {connected ? 'Live' : 'Not live, connecting…'}
    </span>
  )
}
