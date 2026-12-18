import * as React from 'react'
import { Shield } from 'lucide-react'
import { api, errorMessage, type PageResult } from '@/lib/api'
import { formatDate } from '@/lib/utils'
import { Button } from '@/components/ui/button'
import { Badge } from '@/components/ui/badge'
import { EmptyState, Skeleton } from '@/components/ui/feedback'
import { Field, Input } from '@/components/ui/form'
import { PageHeader } from '@/components/shared'

interface AuditEntry {
  id: number
  actorId?: string | null
  action: string
  entityType?: string | null
  entityId?: string | null
  metadata?: Record<string, unknown> | string | null
  ipAddress?: string | null
  correlationId?: string | null
  createdAt: string
}

export default function AdminAuditLogs() {
  const [draftAction, setDraftAction] = React.useState('')
  const [action, setAction] = React.useState('')
  const [page, setPage] = React.useState(0)
  const [data, setData] = React.useState<PageResult<AuditEntry> | null>(null)
  const [loading, setLoading] = React.useState(true)
  const [error, setError] = React.useState<string | null>(null)

  const load = React.useCallback(async () => {
    setLoading(true)
    setError(null)
    const params = new URLSearchParams({ page: String(page), size: '25' })
    if (action.trim()) params.set('action', action.trim().toUpperCase())
    try {
      setData(await api.get<PageResult<AuditEntry>>(`/admin/audit-logs?${params.toString()}`))
    } catch (err) {
      setError(errorMessage(err))
    } finally {
      setLoading(false)
    }
  }, [action, page])

  React.useEffect(() => { void load() }, [load])

  function apply(e: React.FormEvent) {
    e.preventDefault()
    setPage(0)
    setAction(draftAction)
  }

  return (
    <div>
      <PageHeader title="Audit logs" description="Read-only record of security-relevant actions: sign-ins, job changes, stage changes, admin actions and more." />

      <form onSubmit={apply} className="surface mb-5 flex flex-col gap-3 p-4 sm:flex-row sm:items-end">
        <Field label="Action" htmlFor="al-action" className="flex-1" hint="Exact action name, e.g. APPLICATION_STATUS_CHANGED or USER_DISABLED.">
          <Input id="al-action" value={draftAction} onChange={(e) => setDraftAction(e.target.value)} placeholder="APPLICATION_STATUS_CHANGED" />
        </Field>
        <div className="flex gap-2">
          <Button type="button" variant="ghost" onClick={() => { setDraftAction(''); setAction(''); setPage(0) }}>Reset</Button>
          <Button type="submit">Filter</Button>
        </div>
      </form>

      {loading ? (
        <div className="space-y-2">{[0, 1, 2, 3, 4].map((i) => <Skeleton key={i} className="h-12" />)}</div>
      ) : error ? (
        <EmptyState icon={<Shield className="h-4 w-4" />} title="Could not load audit logs" description={error} action={<Button variant="outline" onClick={() => void load()}>Retry</Button>} />
      ) : !data || data.content.length === 0 ? (
        <EmptyState icon={<Shield className="h-4 w-4" />} title="No audit entries found" description={action ? 'No entries match this action name.' : 'Audit entries appear here as actions happen.'} />
      ) : (
        <>
          <p className="mb-3 text-xs text-muted-foreground">{data.totalElements} entries</p>
          <div className="overflow-x-auto rounded-lg border">
            <table className="w-full min-w-[720px] text-left text-sm">
              <thead className="border-b bg-secondary/40 text-xs uppercase tracking-wide text-muted-foreground">
                <tr>
                  <th className="px-4 py-2.5 font-medium">Time</th>
                  <th className="px-4 py-2.5 font-medium">Action</th>
                  <th className="px-4 py-2.5 font-medium">Actor</th>
                  <th className="px-4 py-2.5 font-medium">Entity</th>
                  <th className="px-4 py-2.5 font-medium">Metadata</th>
                </tr>
              </thead>
              <tbody className="divide-y">
                {data.content.map((a) => (
                  <tr key={a.id} className="align-top hover:bg-secondary/20">
                    <td className="whitespace-nowrap px-4 py-3 text-xs text-muted-foreground">{formatDate(a.createdAt, true)}</td>
                    <td className="px-4 py-3"><Badge variant="outline" className="font-mono text-[10px]">{a.action}</Badge></td>
                    <td className="px-4 py-3 font-mono text-[11px] text-muted-foreground">{a.actorId ? a.actorId.slice(0, 8) : 'system'}</td>
                    <td className="px-4 py-3 text-xs">
                      {a.entityType && <span className="font-medium">{a.entityType}</span>}
                      {a.entityId && <span className="block font-mono text-[11px] text-muted-foreground">{a.entityId}</span>}
                    </td>
                    <td className="max-w-xs px-4 py-3">
                      {a.metadata ? (
                        <code className="block max-w-[260px] truncate text-[11px] text-muted-foreground" title={typeof a.metadata === 'string' ? a.metadata : JSON.stringify(a.metadata)}>
                          {typeof a.metadata === 'string' ? a.metadata : JSON.stringify(a.metadata)}
                        </code>
                      ) : <span className="text-xs text-muted-foreground">—</span>}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          {data.totalPages > 1 && (
            <div className="mt-5 flex items-center justify-between text-sm text-muted-foreground">
              <Button variant="outline" size="sm" disabled={page === 0} onClick={() => setPage((p) => p - 1)}>Previous</Button>
              <span>Page {data.page + 1} of {data.totalPages}</span>
              <Button variant="outline" size="sm" disabled={data.last} onClick={() => setPage((p) => p + 1)}>Next</Button>
            </div>
          )}
        </>
      )}
    </div>
  )
}
