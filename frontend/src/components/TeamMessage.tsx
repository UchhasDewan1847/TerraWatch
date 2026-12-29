import { useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { request } from '../api/client'
import type { Alert, AlertMessage } from '../api/types'
import { ErrorMessage } from './ErrorMessage'

const languages = [
  { code: 'en', name: 'English', key: 'english' },
  { code: 'bn', name: 'বাংলা', key: 'bangla' },
] as const

/** A text to read out or to send to the workers. */
export function TeamMessage({ alert }: { alert: Alert }) {
  const [language, setLanguage] = useState<(typeof languages)[number]>(languages[0])
  const [copied, setCopied] = useState<string | null>(null)
  const message = useQuery({
    // Part of "alerts", so it loads again when the alert changes or AI has written a new text
    queryKey: ['alerts', alert.id, 'message'],
    queryFn: () => request<AlertMessage>(`/alerts/${alert.id}/message`),
  })
  const text = message.data?.[language.key]

  return (
    <section className="team-message" aria-label={`Message for the team at ${alert.siteName}`}>
      <div className="links" role="group" aria-label="Language">
        {languages.map((option) => (
          <button
            key={option.code}
            type="button"
            lang={option.code}
            className="link"
            aria-pressed={option.code === language.code}
            onClick={() => setLanguage(option)}
          >
            {option.name}
          </button>
        ))}
      </div>
      <ErrorMessage error={message.error} />
      {text && (
        <>
          <p lang={language.code} className="text">
            {text}
          </p>
          <div className="links">
            <button
              type="button"
              className="quiet"
              onClick={() => navigator.clipboard.writeText(text).then(() => setCopied(text))}
            >
              {copied === text ? 'Copied' : 'Copy text'}
            </button>
            <span className="muted">
              {message.data?.writtenByAi ? 'Written by AI. Times and temperature were checked.' : 'Standard text'}
            </span>
          </div>
        </>
      )}
    </section>
  )
}
