import * as React from 'react'
import { Link } from 'react-router-dom'
import { Briefcase, Pencil, Plus, Trash2, Users } from 'lucide-react'
import { api, errorMessage, type PageResult } from '@/lib/api'
import { formatDate } from '@/lib/utils'
import type { JobSummary } from '@/lib/types'
import { Button } from '@/components/ui/button'
import { Badge } from '@/components/ui/badge'
import { Dialog, EmptyState, Skeleton } from '@/components/ui/feedback'
import { useToast } from '@/components/ui/toast'
import { PageHeader, SkillChip, StatusBadge } from '@/components/shared'

export default function RecruiterJobs() {
  const toast = useToast()
  const [data, setData] = React.useState<PageResult<JobSummary> | null>(null)
  const [page, setPage] = React.useState(0)
  const [loading, setLoading] = React.useState(true)
  const [error, setError] = React.useState<string | null>(null)
  const [busyId, setBusyId] = React.useState<string | null>(null)
  const [deleteTarget, setDeleteTarget] = React.useState<JobSummary | null>(null)

  const load = React.useCallback(async () => {
    setLoading(true)
    setError(null)
    try {
      setData(await api.get<PageResult<JobSummary>>(`/jobs/mine?page=${page}&size=20`))
    } catch (err) {
      setError(errorMessage(err))
    } finally {
      setLoading(false)
    }
  }, [page])

  React.useEffect(() => { void load() }, [load])

  async function changeStatus(job: JobSummary, action: 'publish' | 'close') {
    setBusyId(job.id)
    try {
      await api.post(`/jobs/${job.id}/${action}`)
      toast.success(action === 'publish' ? 'Job published' : 'Job closed')
      await load()
    } catch (err) {
      toast.error('Could not update job', errorMessage(err))
    } finally {
      setBusyId(null)
    }
  }

  async function confirmDelete() {
    if (!deleteTarget) return
    setBusyId(deleteTarget.id)
    try {
      await api.delete(`/jobs/${deleteTarget.id}`)
      toast.success('Draft deleted')
      setDeleteTarget(null)
      await load()
    } catch (err) {
      toast.error('Could not delete draft', errorMessage(err))
    } finally {
      setBusyId(null)
    }
  }

  return (
    <div>
      <PageHeader
        title="My jobs"
        description="Draft, publish and close job postings. Only you can see and manage applicants for these jobs."
        actions={<Link to="/recruiter/jobs/new"><Button><Plus /> Post a job</Button></Link>}
      />

      {loading ? (
        <div className="space-y-3">{[0, 1].map((i) => <Skeleton key={i} className="h-40" />)}</div>
      ) : error ? (
        <EmptyState icon={<Briefcase className="h-4 w-4" />} title="Could not load jobs" description={error} action={<Button variant="outline" onClick={() => void load()}>Retry</Button>} />
      ) : !data || data.content.length === 0 ? (
        <EmptyState icon={<Briefcase className="h-4 w-4" />} title="No jobs yet" description="Create a draft job, add required skills and publish it when it is ready." action={<Link to="/recruiter/jobs/new"><Button><Plus /> Post a job</Button></Link>} />
      ) : (
        <>
          <div className="space-y-3">
            {data.content.map((job) => (
              <div key={job.id} className="surface p-4">
                <div className="flex flex-col gap-3 sm:flex-row sm:items-start sm:justify-between">
                  <div className="min-w-0">
                    <div className="flex flex-wrap items-center gap-2">
                      <h2 className="text-base font-semibold">{job.title}</h2>
                      <StatusBadge status={job.status} />
                    </div>
                    <p className="mt-0.5 text-sm text-muted-foreground">
                      {job.company}{job.location ? ` · ${job.location}` : ''}{job.remote ? ' · Remote' : ''} · {job.experienceLevel} · {job.employmentType.replace('_', ' ').toLowerCase()}
                    </p>
                    <p className="mt-1 text-xs text-muted-foreground">
                      {job.status === 'PUBLISHED' && job.publishedAt ? `Published ${formatDate(job.publishedAt)}` : `Updated ${formatDate(job.updatedAt ?? job.createdAt)}`}
                      {job.applicationCount != null && ` · ${job.applicationCount} ${job.applicationCount === 1 ? 'applicant' : 'applicants'}`}
                    </p>
                  </div>
                  <div className="flex flex-wrap items-center gap-2">
                    <Link to={`/recruiter/jobs/${job.id}/applicants`}>
                      <Button size="sm" variant="outline"><Users /> Applicants</Button>
                    </Link>
                    <Link to={`/recruiter/jobs/${job.id}/edit`}>
                      <Button size="sm" variant="outline"><Pencil /> Edit</Button>
                    </Link>
                    {job.status === 'DRAFT' && (
                      <Button size="sm" loading={busyId === job.id} onClick={() => void changeStatus(job, 'publish')}>Publish</Button>
                    )}
                    {job.status === 'PUBLISHED' && (
                      <Button size="sm" variant="ghost" loading={busyId === job.id} onClick={() => void changeStatus(job, 'close')}>Close</Button>
                    )}
                    {job.status === 'CLOSED' && (
                      <Button size="sm" variant="outline" loading={busyId === job.id} onClick={() => void changeStatus(job, 'publish')}>Reopen</Button>
                    )}
                    {job.status === 'DRAFT' && (
                      <Button size="sm" variant="ghost" className="text-destructive hover:bg-destructive/10 hover:text-destructive" onClick={() => setDeleteTarget(job)} aria-label={`Delete ${job.title}`}>
                        <Trash2 />
                      </Button>
                    )}
                  </div>
                </div>
                {!!job.skills?.length && (
                  <div className="mt-3 flex flex-wrap gap-1.5">
                    {job.skills.map((s) => <SkillChip key={s} name={s} tone="muted" />)}
                  </div>
                )}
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

      <Dialog
        open={!!deleteTarget}
        onClose={() => setDeleteTarget(null)}
        title="Delete this draft?"
        description={deleteTarget ? `"${deleteTarget.title}" will be removed permanently. Published jobs cannot be deleted, only closed.` : undefined}
        footer={
          <>
            <Button variant="outline" onClick={() => setDeleteTarget(null)}>Cancel</Button>
            <Button variant="destructive" loading={busyId === deleteTarget?.id} onClick={() => void confirmDelete()}>Delete draft</Button>
          </>
        }
      />
    </div>
  )
}
