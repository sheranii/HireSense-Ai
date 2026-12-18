import * as React from 'react'
import { Flag } from 'lucide-react'
import { api, errorMessage, type PageResult } from '@/lib/api'
import { formatDate, relativeTime } from '@/lib/utils'
import { Button } from '@/components/ui/button'
import { EmptyState, Skeleton } from '@/components/ui/feedback'
import { Field, Select } from '@/components/ui/form'
import { useToast } from '@/components/ui/toast'
import { PageHeader, StatusBadge } from '@/components/shared'

interface Report {
  id: number
  reporterId: string
  jobId?: string | null
  applicationId?: string | null
  reason: string
  details?: string | null
  status: string
  createdAt: string
}

export default function AdminReports() {
  const toast = useToast()
  const [status, setStatus] = React.useState('OPEN')
  const [page, setPage] = React.useState(0)
  const [data, setData] = React.useState<PageResult<Report> | null>(null)
  const [loading, setLoading] = React.useState(true)
  const [error, setError] = React.useState<string | null>(null)
  const [busyId, setBusyId] = React.useState<number | null>(null)

  const load = React.useCallback(async () => {
    setLoading(true)
    setError(null)
    const params = new URLSearchParams({ page: String(page), size: '20' })
    if (status) params.set('status', status)
    try {
      setData(await api.get<PageResult<Report>>(`/admin/reports?${params.toString()}`))
    } catch (err) {
      setError(errorMessage(err))
    } finally {
      setLoading(false)
    }
  }, [status, page])

  React.useEffect(() => { void load() }, [load])

  async function resolve(report: Report, next: 'DISMISSED' | 'ACTIONED') {
    setBusyId(report.id)
    try {
      await api.patch(`/admin/reports/${report.id}`, { status: next })
      toast.success(next === 'DISMISSED' ? 'Report dismissed' : 'Report marked as actioned')
      await load()
    } catch (err) {
      toast.error('Could not update report', errorMessage(err))
    } finally {
      setBusyId(null)
    }
  }

  return (
    <div>
      <PageHeader title="Content reports" description="Reports submitted by candidates and recruiters about jobs or applications." />

      <div className="surface mb-5 flex flex-col gap-3 p-4 sm:flex-row sm:items-end">
        <Field label="Status" htmlFor="r-status" className="w-full sm:w-52">
          <Select id="r-status" value={status} onChange={(e) => { setStatus(e.target.value); setPage(0) }}>
            <option value="OPEN">Open</option>
            <option value="DISMISSED">Dismissed</option>
            <option value="ACTIONED">Actioned</option>
            <option value="">All reports</option>
          </Select>
        </Field>
        <Button variant="outline" onClick={() => void load()}>Refresh</Button>
      </div>

      {loading ? (
        <div className="space-y-2">{[0, 1, 2].map((i) => <Skeleton key={i} className="h-24" />)}</div>
      ) : error ? (
        <EmptyState icon={<Flag className="h-4 w-4" />} title="Could not load reports" description={error} action={<Button variant="outline" onClick={() => void load()}>Retry</Button>} />
      ) : !data || data.content.length === 0 ? (
        <EmptyState icon={<Flag className="h-4 w-4" />} title="No reports in this view" description="When a user reports a job or an application, it appears here." />
      ) : (
        <>
          <div className="space-y-3">
            {data.content.map((r) => (
              <div key={r.id} className="surface p-4">
                <div className="flex flex-col gap-3 sm:flex-row sm:items-start sm:justify-between">
                  <div className="min-w-0">
                    <div className="flex flex-wrap items-center gap-2">
                      <p className="text-sm font-semibold">{r.reason}</p>
                      <StatusBadge status={r.status} />
                    </div>
                    <p className="mt-1 text-xs text-muted-foreground">
                      Reported {formatDate(r.createdAt, true)} ({relativeTime(r.createdAt)}) · Reporter {r.reporterId}
                    </p>
                    <p className="mt-1 text-xs text-muted-foreground">
                      {r.jobId ? `Job ${r.jobId}` : r.applicationId ? `Application ${r.applicationId}` : 'No target'}
                    </p>
                    {r.details && <p className="mt-2 whitespace-pre-line text-sm text-muted-foreground">{r.details}</p>}
                  </div>
                  {r.status === 'OPEN' && (
                    <div className="flex shrink-0 flex-wrap gap-2">
                      <Button size="sm" variant="outline" loading={busyId === r.id} onClick={() => void resolve(r, 'DISMISSED')}>Dismiss</Button>
                      <Button size="sm" loading={busyId === r.id} onClick={() => void resolve(r, 'ACTIONED')}>Mark actioned</Button>
                    </div>
                  )}
                </div>
              </div>
            ))}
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
