import * as React from 'react'
import { Link } from 'react-router-dom'
import { CalendarClock, CheckCheck, XCircle } from 'lucide-react'
import { api, errorMessage } from '@/lib/api'
import { formatDate } from '@/lib/utils'
import type { InterviewRow } from '@/lib/types'
import { Button } from '@/components/ui/button'
import { Badge } from '@/components/ui/badge'
import { EmptyState, Skeleton } from '@/components/ui/feedback'
import { useToast } from '@/components/ui/toast'
import { PageHeader, StatusBadge } from '@/components/shared'

const FILTERS = ['ALL', 'SCHEDULED', 'COMPLETED', 'CANCELLED']

export default function RecruiterInterviews() {
  const toast = useToast()
  const [interviews, setInterviews] = React.useState<InterviewRow[]>([])
  const [loading, setLoading] = React.useState(true)
  const [error, setError] = React.useState<string | null>(null)
  const [filter, setFilter] = React.useState('ALL')
  const [busyId, setBusyId] = React.useState<string | null>(null)

  const load = React.useCallback(async () => {
    setLoading(true)
    setError(null)
    try {
      setInterviews(await api.get<InterviewRow[]>('/interviews'))
    } catch (err) {
      setError(errorMessage(err))
    } finally {
      setLoading(false)
    }
  }, [])

  React.useEffect(() => { void load() }, [load])

  async function act(id: string, action: 'complete' | 'cancel') {
    setBusyId(id)
    try {
      await api.post(`/recruiter/interviews/${id}/${action}`)
      toast.success(action === 'complete' ? 'Interview marked as completed' : 'Interview cancelled')
      await load()
    } catch (err) {
      toast.error('Could not update interview', errorMessage(err))
    } finally {
      setBusyId(null)
    }
  }

  const visible = interviews.filter((i) => filter === 'ALL' || i.status === filter)

  return (
    <div>
      <PageHeader title="Interviews" description="All interviews you scheduled across your jobs." />

      <div className="mb-5 flex flex-wrap gap-1.5">
        {FILTERS.map((f) => (
          <button
            key={f}
            onClick={() => setFilter(f)}
            className={`rounded-full border px-3 py-1 text-xs font-medium transition-colors ${filter === f ? 'border-primary bg-primary/15 text-primary' : 'text-muted-foreground hover:bg-secondary/60'}`}
          >
            {f === 'ALL' ? `All (${interviews.length})` : `${f.charAt(0) + f.slice(1).toLowerCase()} (${interviews.filter((i) => i.status === f).length})`}
          </button>
        ))}
      </div>

      {loading ? (
        <div className="space-y-2">{[0, 1, 2].map((i) => <Skeleton key={i} className="h-24" />)}</div>
      ) : error ? (
        <EmptyState icon={<CalendarClock className="h-4 w-4" />} title="Could not load interviews" description={error} action={<Button variant="outline" onClick={() => void load()}>Retry</Button>} />
      ) : visible.length === 0 ? (
        <EmptyState icon={<CalendarClock className="h-4 w-4" />} title="No interviews here" description="Schedule an interview from a shortlisted applicant's review page." />
      ) : (
        <div className="space-y-3">
          {visible.map((i) => (
            <div key={i.id} className="surface flex flex-col gap-3 p-4 sm:flex-row sm:items-center sm:justify-between">
              <div className="min-w-0">
                <div className="flex flex-wrap items-center gap-2">
                  <p className="text-sm font-semibold">{i.candidateName}</p>
                  <StatusBadge status={i.status} />
                </div>
                <p className="mt-0.5 text-xs text-muted-foreground">
                  {i.jobTitle} · {formatDate(i.scheduledAt, true)} · {i.durationMinutes} min · <Badge variant="outline">{i.mode}</Badge>
                </p>
                {i.locationOrLink && <p className="mt-1 text-xs break-all text-muted-foreground">{i.locationOrLink}</p>}
                {i.notes && <p className="mt-1 text-xs text-muted-foreground">{i.notes}</p>}
              </div>
              <div className="flex shrink-0 flex-wrap gap-2">
                <Link to={`/recruiter/applications/${i.applicationId}`}><Button size="sm" variant="outline">Open application</Button></Link>
                {i.status === 'SCHEDULED' && (
                  <>
                    <Button size="sm" loading={busyId === i.id} onClick={() => void act(i.id, 'complete')}><CheckCheck /> Complete</Button>
                    <Button size="sm" variant="ghost" className="text-destructive hover:bg-destructive/10 hover:text-destructive" loading={busyId === i.id} onClick={() => void act(i.id, 'cancel')}><XCircle /> Cancel</Button>
                  </>
                )}
              </div>
            </div>
          ))}
        </div>
      )}
    </div>
  )
}
