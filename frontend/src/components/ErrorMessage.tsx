import { ApiError } from '../api/client'

export function ErrorMessage({ error }: { error: unknown }) {
  if (!error) return null
  const reasons = error instanceof ApiError ? error.errors : []
  const message = error instanceof ApiError ? error.message : 'Could not reach the server. Is the backend running?'
  return (
    <div className="error" role="alert">
      {reasons.length > 0 ? (
        <ul>
          {reasons.map((reason) => (
            <li key={reason}>{reason}</li>
          ))}
        </ul>
      ) : (
        message
      )}
    </div>
  )
}
