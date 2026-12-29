import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useEffect, useRef, useState } from 'react'
import type { FormEvent } from 'react'
import { request } from '../api/client'
import type { DataImport, ImportType, RowError } from '../api/types'
import { ErrorMessage } from '../components/ErrorMessage'
import { timeAgo } from '../lib/format'

const examples: Record<ImportType, { label: string; csv: string; help: string }> = {
  SITES: {
    label: 'Work sites',
    csv: 'name,latitude,longitude,timezone,alert_level,contacts\nOld Mill,23.81,90.41,Asia/Dhaka,DANGER,\n',
    help: 'Contacts are the emails of people in your team, separated by spaces. The first one is told first.',
  },
  INCIDENTS: {
    label: 'Incidents',
    csv: 'reference,site,occurred_at,type,lost_days,description\nOLD-1,Old Mill,2024-05-14 13:30,HEAT_ILLNESS,2,Felt dizzy near the loading dock\n',
    help: 'Import the sites first. Use the local time at the site. Types: HEAT_ILLNESS, INJURY, NEAR_MISS, OTHER. Leave out names and medical details.',
  },
}

const busy = (item: DataImport) => item.status === 'WAITING' || item.status === 'RUNNING'

export function ImportPage() {
  const queries = useQueryClient()
  const imports = useQuery({
    queryKey: ['imports'],
    queryFn: () => request<DataImport[]>('/imports'),
    refetchInterval: (query) => (query.state.data?.some(busy) ? 1000 : false),
  })

  // A finished import changes what the other pages show
  const running = imports.data?.some(busy) ?? false
  const wasRunning = useRef(false)
  useEffect(() => {
    if (wasRunning.current && !running) {
      void queries.invalidateQueries({ queryKey: ['sites'] })
      void queries.invalidateQueries({ queryKey: ['reports'] })
    }
    wasRunning.current = running
  }, [running, queries])

  return (
    <main className="page">
      <h1>Import old records</h1>
      <div className="split">
        <UploadForm />
        <section>
          <h2>Latest imports</h2>
          <ErrorMessage error={imports.error} />
          {imports.data?.length === 0 && <p className="muted">Nothing imported yet.</p>}
          <ul className="imports">
            {imports.data?.map((item) => (
              <ImportItem key={item.id} item={item} />
            ))}
          </ul>
        </section>
      </div>
    </main>
  )
}

function UploadForm() {
  const queries = useQueryClient()
  const [type, setType] = useState<ImportType>('SITES')
  const upload = useMutation({
    mutationFn: (body: FormData) => request<DataImport>('/imports', { method: 'POST', body }),
    onSuccess: () => queries.invalidateQueries({ queryKey: ['imports'] }),
  })
  const example = examples[type]

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const form = event.currentTarget
    upload.mutate(new FormData(form), { onSuccess: () => form.reset() })
  }

  return (
    <form onSubmit={submit} className="boxed" onReset={() => setType('SITES')}>
      <label>
        What is in the file?
        <select name="type" value={type} onChange={(event) => setType(event.target.value as ImportType)}>
          {(Object.keys(examples) as ImportType[]).map((key) => (
            <option key={key} value={key}>
              {examples[key].label}
            </option>
          ))}
        </select>
      </label>
      <label>
        CSV file
        <input name="file" type="file" accept=".csv,text/csv" required />
        <small>
          At most 5 MB.{' '}
          <a href={`data:text/csv;charset=utf-8,${encodeURIComponent(example.csv)}`} download={`${type.toLowerCase()}.csv`}>
            Download an example
          </a>
        </small>
      </label>
      <p className="muted">{example.help}</p>
      <ErrorMessage error={upload.error} />
      <button disabled={upload.isPending}>{upload.isPending ? 'Uploading…' : 'Import'}</button>
    </form>
  )
}

const statusNames: Record<DataImport['status'], string> = {
  WAITING: 'Waiting',
  RUNNING: 'Importing…',
  COMPLETED: 'Finished',
  FAILED: 'Stopped by a technical problem',
}

function ImportItem({ item }: { item: DataImport }) {
  const queries = useQueryClient()
  const [open, setOpen] = useState(false)
  const errors = useQuery({
    queryKey: ['imports', item.id, 'errors', item.rejected],
    queryFn: () => request<RowError[]>(`/imports/${item.id}/errors`),
    enabled: open,
  })
  const retry = useMutation({
    mutationFn: () => request<void>(`/imports/${item.id}/retry`, { method: 'POST' }),
    onSettled: () => queries.invalidateQueries({ queryKey: ['imports'] }),
  })

  return (
    <li>
      <strong>{item.fileName}</strong>
      <span className="muted">
        {examples[item.type].label}, {timeAgo(item.createdAt)}
      </span>
      <span className={item.status === 'FAILED' ? 'warning' : undefined}>{statusNames[item.status]}</span>
      <span>
        {item.added} added, {item.alreadyThere} already there, {item.rejected} rejected
      </span>
      {item.status === 'FAILED' && (
        <div className="actions">
          <button type="button" className="quiet" disabled={retry.isPending} onClick={() => retry.mutate()}>
            Continue
          </button>
          <span className="muted">Rows that were saved are not imported twice.</span>
        </div>
      )}
      <ErrorMessage error={retry.error ?? errors.error} />
      {item.rejected > 0 && (
        <button type="button" className="link" aria-expanded={open} onClick={() => setOpen(!open)}>
          {open ? 'Hide rejected rows' : 'Show rejected rows'}
        </button>
      )}
      {open && errors.data && (
        <>
          <ul className="history">
            {errors.data.map((error) => (
              <li key={error.line}>
                <span className="muted">Line {error.line}</span> {error.reason}
              </li>
            ))}
          </ul>
          <p className="muted">
            {item.rejected > errors.data.length && `Only the first ${errors.data.length} are shown. `}
            Correct these rows and import the same file again.
          </p>
        </>
      )}
    </li>
  )
}
