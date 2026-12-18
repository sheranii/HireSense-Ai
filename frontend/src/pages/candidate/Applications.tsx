import * as React from 'react'
import { Link } from 'react-router-dom'
import { ClipboardList } from 'lucide-react'
import { api, errorMessage, type PageResult } from '@/lib/api'
import { formatDate } from '@/lib/utils'
import type { ApplicationRow } from '@/lib/types'
import { Button } from '@/components/ui/button'
import { EmptyState, Skeleton } from '@/components/ui/feedback'
import { MatchScoreBadge, PageHeader, StatusBadge } from '@/components/shared'

export default function CandidateApplications() {
  const [data, setData] = React.useState<PageResult<ApplicationRow> | null>(null)
  const [page, setPage] = React.useState(0)
  const [loading, setLoading] = React.useState(true)
  const [error, setError] = React.useState<string | null>(null)

  const load = React.useCallback(async () => {
    setLoading(true)
    setError(null)
    try {
      setData(await api.get<PageResult<ApplicationRow>>(`/applications/mine?page=${page}&size=20`))
    } catch (err) {
      setError(errorMessage(err))
    } finally {
      setLoading(false)
    }
  }, [page])

  React.useEffect(() => { void load() }, [load])

  return (
    <div>
      <PageHeader title="My applications" description="Track every application, its current stage and your match score." />

      {loading ? (
        <div className="space-y-2">{[0, 1, 2].map((i) => <Skeleton key={i} className="h-20" />)}</div>
      ) : error ? (
        <EmptyState icon={<ClipboardList className="h-4 w-4" />} title="Could not load applications" description={error} action={<Button variant="outline" onClick={() => void load()}>Retry</Button>} />
      ) : !data || data.content.length === 0 ? (
        <EmptyState icon={<ClipboardList className="h-4 w-4" />} title="No applications yet" description="Find a role you like and apply with one of your resumes." action={<Link to="/candidate/jobs"><Button>Find jobs</Button></Link>} />
      ) : (
        <>
          <div className="space-y-2.5">
            {data.content.map((a) => (
              <Link key={a.id} to={`/candidate/applications/${a.id}`} className="surface flex flex-col gap-2 p-4 transition-colors hover:border-primary/40 sm:flex-row sm:items-center sm:justify-between">
                <div className="min-w-0">
                  <p className="truncate text-sm font-semibold">{a.job.title}</p>
                  <p className="mt-0.5 text-xs text-muted-foreground">
                    {a.job.company}{a.job.location ? ` · ${a.job.location}` : ''} · Applied {formatDate(a.createdAt)}
                  </p>
                </div>
                <div className="flex shrink-0 flex-wrap items-center gap-2">
                  <MatchScoreBadge score={a.matchScore} />
                  <StatusBadge status={a.status} />
                </div>
              </Link>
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
