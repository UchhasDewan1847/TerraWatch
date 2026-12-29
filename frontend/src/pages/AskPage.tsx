import { useMutation } from '@tanstack/react-query'
import { useState } from 'react'
import { request } from '../api/client'
import type { Answer } from '../api/types'
import { ErrorMessage } from '../components/ErrorMessage'

const examples = ['How often should people drink?', 'How do I start a new worker in hot weather?', 'কত ঘন ঘন পানি পান করা উচিত?']

export function AskPage() {
  const [text, setText] = useState('')
  const ask = useMutation({
    mutationFn: (question: string) => request<Answer>('/questions', { method: 'POST', body: { text: question } }),
  })

  return (
    <main className="page">
      <h1>Ask about working in the heat</h1>
      <section className="error" aria-label="Emergency">
        <strong>Is someone confused, fainting or very hot?</strong> Do not ask here. Call an ambulance now (Bangladesh
        999, Europe 112), move the person into the shade and cool them with water.
      </section>
      <form
        className="boxed"
        onSubmit={(event) => {
          event.preventDefault()
          ask.mutate(text)
        }}
      >
        <label>
          Your question, in any language
          <textarea required maxLength={500} rows={2} value={text} onChange={(event) => setText(event.target.value)} />
          <small>Please do not write names or health details of real people.</small>
        </label>
        <div className="actions">
          <button type="submit" disabled={ask.isPending || !text.trim()}>
            {ask.isPending ? 'Looking for an answer…' : 'Ask'}
          </button>
          {examples.map((example) => (
            <button
              key={example}
              type="button"
              className="link"
              disabled={ask.isPending}
              onClick={() => {
                setText(example)
                ask.mutate(example)
              }}
            >
              {example}
            </button>
          ))}
        </div>
      </form>
      <ErrorMessage error={ask.error} />
      <div aria-live="polite">{ask.data && !ask.isPending && <AnswerView answer={ask.data} />}</div>
      <p className="note">
        The guidance is our own summary of public advice and has not been checked by a professional. The rules of your
        country and your doctor come first.
      </p>
    </main>
  )
}

function AnswerView({ answer }: { answer: Answer }) {
  const answered = answer.status === 'ANSWERED'
  return (
    <section className="boxed answer">
      <h2>
        {answered && 'Answer'}
        {answer.status === 'NOT_COVERED' && 'Our guidance does not answer this'}
        {answer.status === 'SECTIONS_ONLY' && 'What our guidance says'}
      </h2>
      {answered && (
        <>
          <p className="text">{answer.text}</p>
          <p className="muted">Written by AI from the passages below. It can be wrong, so please check them.</p>
        </>
      )}
      {!answered && <p className="muted">These sections come closest to your question. They may not fit it.</p>}
      <ul className="sources">
        {answer.sources.map((source, index) => (
          <li key={index}>
            <h3>
              {source.title}: {source.section}
            </h3>
            <blockquote>{source.text}</blockquote>
            <a href={source.url} target="_blank" rel="noreferrer">
              Read more at {new URL(source.url).hostname}
            </a>
          </li>
        ))}
      </ul>
    </section>
  )
}
