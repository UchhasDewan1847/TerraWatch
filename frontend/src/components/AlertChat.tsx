import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useEffect, useLayoutEffect, useRef, useState, type FormEvent, type ReactNode } from 'react'
import { request } from '../api/client'
import type { Alert, ChatMessage, ChatUpdate } from '../api/types'
import { useAuth } from '../auth/auth'
import { merge, PAGE_SIZE, refresh } from '../lib/chat'
import { siteTime } from '../lib/heat'
import { useLive, useTopic } from '../live/live'
import { ErrorMessage } from './ErrorMessage'

const TYPING_SHOWN_MS = 4000
const TYPING_SENT_EVERY_MS = 2000

export function AlertChat({ alert }: { alert: Alert }) {
  const me = useAuth().session?.user.id
  const { connected, send } = useLive()
  const queries = useQueryClient()
  const key = ['chat', alert.id]
  const path = `/alerts/${alert.id}/messages`
  const [text, setText] = useState('')
  const [typing, setTyping] = useState<{ userId: number; userName: string } | null>(null)
  const [reachedStart, setReachedStart] = useState(false)
  const clientId = useRef(crypto.randomUUID())
  const typingSentAt = useRef(0)
  const closed = alert.state === 'CLOSED'

  const add = (messages: ChatMessage[]) =>
    queries.setQueryData<ChatMessage[]>(key, (known) => merge(known ?? [], messages))

  const messages = useQuery({
    queryKey: key,
    queryFn: async () => {
      const newest = await request<ChatMessage[]>(path)
      return refresh(queries.getQueryData<ChatMessage[]>(key) ?? [], newest)
    },
    refetchInterval: connected || closed ? false : 10_000,
  })
  const older = useMutation({
    mutationFn: () => request<ChatMessage[]>(`${path}?before=${messages.data![0].id}`),
    onSuccess: (page) => {
      setReachedStart(page.length < PAGE_SIZE)
      add(page)
    },
  })
  const post = useMutation({
    mutationFn: (body: { clientId: string; text: string }) => request<ChatMessage>(path, { method: 'POST', body }),
    onSuccess: (message) => {
      add([message])
      setText('')
      clientId.current = crypto.randomUUID()
    },
  })

  useTopic<ChatUpdate>(`/topic/alerts/${alert.id}/chat`, (update) => {
    if (update.message) {
      add([update.message])
      if (update.message.userId === typing?.userId) setTyping(null)
    }
    if (update.typing && update.typing.userId !== me) setTyping(update.typing)
  })
  useEffect(() => {
    if (!typing) return
    const timer = setTimeout(() => setTyping(null), TYPING_SHOWN_MS)
    return () => clearTimeout(timer)
  }, [typing])

  function change(value: string) {
    // The same id is only right for the same text, for example after a lost answer
    if (post.isError) {
      clientId.current = crypto.randomUUID()
      post.reset()
    }
    setText(value)
    if (value && Date.now() - typingSentAt.current > TYPING_SENT_EVERY_MS) {
      typingSentAt.current = Date.now()
      send(`/app/alerts/${alert.id}/typing`)
    }
  }

  function submit(event: FormEvent) {
    event.preventDefault()
    if (text.trim() && !post.isPending) post.mutate({ clientId: clientId.current, text: text.trim() })
  }

  const list = messages.data ?? []
  const mayHaveOlder = !reachedStart && list.length >= PAGE_SIZE

  return (
    <section className="chat" aria-label={`Chat about ${alert.siteName}`}>
      <ErrorMessage error={messages.error ?? older.error} />
      <MessageList newest={list.at(-1)?.id}>
        {mayHaveOlder && (
          <li className="older">
            <button type="button" className="link" disabled={older.isPending} onClick={() => older.mutate()}>
              Show older messages
            </button>
          </li>
        )}
        {messages.isSuccess && list.length === 0 && (
          <li className="muted">{closed ? 'Nobody wrote anything.' : 'No messages yet. Everyone who can see this alert can read here.'}</li>
        )}
        {list.map((message) => (
          <li key={message.id} className={message.userId === me ? 'mine' : undefined}>
            <small>
              {message.userId === me ? 'You' : message.userName},{' '}
              <time dateTime={message.sentAt}>{siteTime(message.sentAt, alert.timezone)}</time>
            </small>
            <span>{message.text}</span>
          </li>
        ))}
      </MessageList>
      {closed ? (
        <p className="muted">This alert has ended, so its chat is read-only.</p>
      ) : (
        <>
          <p className="muted typing">{typing && `${typing.userName} is typing…`}</p>
          <ErrorMessage error={post.error} />
          <form onSubmit={submit}>
            <input
              aria-label="Message"
              placeholder="Write a message"
              autoComplete="off"
              maxLength={1000}
              value={text}
              readOnly={post.isPending}
              onChange={(event) => change(event.target.value)}
            />
            <button type="submit" disabled={post.isPending || !text.trim()}>
              Send
            </button>
          </form>
        </>
      )}
    </section>
  )
}

/** Follows new messages, but does not move while someone is reading older ones. */
function MessageList({ newest, children }: { newest?: string; children: ReactNode }) {
  const list = useRef<HTMLOListElement>(null)
  const atEnd = useRef(true)
  useLayoutEffect(() => {
    if (list.current && atEnd.current) list.current.scrollTop = list.current.scrollHeight
  }, [newest])
  return (
    <ol
      ref={list}
      role="log"
      tabIndex={0}
      onScroll={({ currentTarget: { scrollTop, scrollHeight, clientHeight } }) => {
        atEnd.current = scrollHeight - scrollTop - clientHeight < 40
      }}
    >
      {children}
    </ol>
  )
}
