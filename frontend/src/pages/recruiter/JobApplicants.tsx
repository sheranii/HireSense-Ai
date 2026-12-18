import * as React from 'react'
import { Link, useParams } from 'react-router-dom'
import { Search, Users } from 'lucide-react'
import { api, errorMessage, type PageResult } from '@/lib/api'
import { formatDate, humanize, relativeTime } from '@/lib/utils'
import type { ApplicationRow, JobDetail, MatchSkill } from '@/lib/types'
import { Button } from '@/components/ui/button'
import { Card, CardContent } from '@/components/ui/card'
import { Field, Input, Select } from '@/components/ui/form'
import { EmptyState, Skeleton } from '@/components/ui/feedback'
import { BackLink, MatchScoreBadge, PageHeader, SkillChip, StatusBadge } from '@/components/shared'

const STATUSES = ['APPLIED', 'UNDER_REVIEW', 'SHORTLISTED', 'INTERVIEW_SCHEDULED', 'INTERVIEW_COMPLETED', 'OFFERED', 'REJECTED', 'WITHDRAWN']

export default function JobApplicants() {
  const { id: jobId } = useParams<{ id: string }>()
  const [job, setJob] = React.useState<JobDetail | null>(null)
  const [jobError, setJobError] = React.useState<string | null>(null)
  const [draft, setDraft] = React.useState({ status: '', q: '', skill: '' })
  const [filters, setFilters] = React.useState({ status: '', q: '', skill: '' })
  const [page, setPage] = React.useState(0)
  const [data, setData] = React.useState<PageResult<ApplicationRow> | null>(null)
  const [loading, setLoading] = React.useState(true)
  const [error, setError] = React.useState<string | null>(null)

  React.useEffect(() => {
    if (!jobId) return
    api.get<JobDetail>(`/jobs/${jobId}`)
      .then(setJob)
      .catch((err) => setJobError(errorMessage(err)))
  }, [jobId])

  const load = React.useCallback(async () => {
    if (!jobId) return
    setLoading(true)
    setError(null)
    const params = new URLSearchParams({ page: String(page), size: '20' })
    if (filters.status) params.set('status', filters.status)
    if (filters.q.trim()) params.set('q', filters.q.trim())
    if (filters.skill.trim()) params.set('skill', filters.skill.trim())
    try {
      setData(await api.get<PageResult<ApplicationRow>>(`/recruiter/jobs/${jobId}/applications?${params.toString()}`))
    } catch (err) {
      setError(errorMessage(err))
    } finally {
      setLoading(false)
    }
  }, [jobId, filters, page])

  React.useEffect(() => { void load() }, [load])

  function applyFilters(e: React.FormEvent) {
    e.preventDefault()
    setPage(0)
    setFilters({ ...draft })
  }

  function reset() {
    setDraft({ status: '', q: '', skill: '' })
    setFilters({ status: '', q: '', skill: '' })
    setPage(0)
  }

  return (
    <div>
      <BackLink to="/recruiter/jobs">Back to my jobs</BackLink>
      <PageHeader
        title={job ? `Applicants — ${job.title}` : 'Applicants'}
        description={job ? `${job.company} · ${job.status === 'PUBLISHED' ? 'Published' : humanize(job.status)} · Only you can see these applicants.` : undefined}
        actions={<Link to={`/recruiter/jobs/${jobId}/edit`}><Button variant="outline" size="sm">Edit job</Button></Link>}
      />
      {jobError && <p className="mb-4 rounded-md border border-destructive/30 bg-destructive/10 px-3 py-2 text-sm text-destructive">{jobError}</p>}

      <form onSubmit={applyFilters} className="surface mb-5 grid gap-3 p-4 sm:grid-cols-2 lg:grid-cols-4">
        <Field label="Search" htmlFor="a-q">
          <Input id="a-q" value={draft.q} onChange={(e) => setDraft({ ...draft, q: e.target.value })} placeholder="Candidate name or email" />
        </Field>
        <Field label="Skill" htmlFor="a-skill">
          <Input id="a-skill" value={draft.skill} onChange={(e) => setDraft({ ...draft, skill: e.target.value })} placeholder="e.g. Java" />
        </Field>
        <Field label="Stage" htmlFor="a-status">
          <Select id="a-status" value={draft.status} onChange={(e) => setDraft({ ...draft, status: e.target.value })}>
            <option value="">All stages</option>
            {STATUSES.map((s) => <option key={s} value={s}>{humanize(s)}</option>)}
          </Select>
        </Field>
        <div className="flex items-end gap-2">
          <Button type="button" variant="ghost" onClick={reset}>Reset</Button>
          <Button type="submit" className="flex-1"><Search /> Apply filters</Button>
        </div>
      </form>

      {loading ? (
        <div className="space-y-2">{[0, 1, 2].map((i) => <Skeleton key={i} className="h-24" />)}</div>
      ) : error ? (
        <EmptyState icon={<Users className="h-4 w-4" />} title="Could not load applicants" description={error} action={<Button variant="outline" onClick={() => void load()}>Retry</Button>} />
      ) : !data || data.content.length === 0 ? (
        <EmptyState
          icon={<Users className="h-4 w-4" />}
          title="No applicants match"
          description={filters.q || filters.skill || filters.status ? 'Try different filters.' : job?.status === 'PUBLISHED' ? 'No one has applied yet. Applicants appear here with their match score.' : 'Publish this job to receive applications.'}
          action={(filters.q || filters.skill || filters.status) ? <Button variant="outline" onClick={reset}>Clear filters</Button> : undefined}
        />
      ) : (
        <>
          <p className="mb-3 text-xs text-muted-foreground">{data.totalElements} {data.totalElements === 1 ? 'applicant' : 'applicants'} · sorted by match score</p>
          <div className="space-y-3">
            {data.content.map((a) => (
              <Card key={a.id}>
                <CardContent className="flex flex-col gap-3 p-4 sm:flex-row sm:items-start sm:justify-between">
                  <div className="min-w-0 flex-1">
                    <div className="flex flex-wrap items-center gap-2">
                      <Link to={`/recruiter/applications/${a.id}`} className="text-sm font-semibold hover:text-primary hover:underline">{a.candidate.fullName}</Link>
                      <StatusBadge status={a.status} />
                      <MatchScoreBadge score={a.matchScore} />
                    </div>
                    <p className="mt-0.5 text-xs text-muted-foreground">
                      {a.candidate.email} · Applied {formatDate(a.createdAt)} ({relativeTime(a.createdAt)})
                    </p>
                    {!!a.matchedSkills?.length && (
                      <div className="mt-2 flex flex-wrap items-center gap-1">
                        <span className="mr-1 text-[11px] uppercase tracking-wide text-muted-foreground">Matched</span>
                        {a.matchedSkills.slice(0, 6).map((s: MatchSkill) => <SkillChip key={s.name} name={s.name} tone="success" />)}
                        {a.matchedSkills.length > 6 && <span className="text-[11px] text-muted-foreground">+{a.matchedSkills.length - 6}</span>}
                      </div>
                    )}
                    {!!a.missingSkills?.length && (
                      <div className="mt-1.5 flex flex-wrap items-center gap-1">
                        <span className="mr-1 text-[11px] uppercase tracking-wide text-muted-foreground">Missing</span>
                        {a.missingSkills.slice(0, 6).map((s: MatchSkill) => <SkillChip key={s.name} name={s.name} tone="warning" />)}
                        {a.missingSkills.length > 6 && <span className="text-[11px] text-muted-foreground">+{a.missingSkills.length - 6}</span>}
                      </div>
                    )}
                  </div>
                  <div className="shrink-0">
                    <Link to={`/recruiter/applications/${a.id}`}><Button size="sm">Review application</Button></Link>
                  </div>
                </CardContent>
              </Card>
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
