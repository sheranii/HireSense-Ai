import * as React from 'react'
import { Link } from 'react-router-dom'
import { Briefcase, MapPin, Search } from 'lucide-react'
import { api, errorMessage, type PageResult } from '@/lib/api'
import { formatDate, relativeTime } from '@/lib/utils'
import type { JobSummary } from '@/lib/types'
import { Button } from '@/components/ui/button'
import { Field, Input, Select } from '@/components/ui/form'
import { EmptyState, Skeleton } from '@/components/ui/feedback'
import { Badge } from '@/components/ui/badge'
import { PageHeader, SkillChip } from '@/components/shared'

interface Filters {
  q: string
  location: string
  remote: boolean
  level: string
  type: string
  sort: string
}

const EMPTY: Filters = { q: '', location: '', remote: false, level: '', type: '', sort: 'newest' }

export default function CandidateJobs() {
  const [draft, setDraft] = React.useState<Filters>(EMPTY)
  const [filters, setFilters] = React.useState<Filters>(EMPTY)
  const [page, setPage] = React.useState(0)
  const [data, setData] = React.useState<PageResult<JobSummary> | null>(null)
  const [loading, setLoading] = React.useState(true)
  const [error, setError] = React.useState<string | null>(null)

  const load = React.useCallback(async () => {
    setLoading(true)
    setError(null)
    const params = new URLSearchParams({ page: String(page), size: '10', sort: filters.sort })
    if (filters.q.trim()) params.set('q', filters.q.trim())
    if (filters.location.trim()) params.set('location', filters.location.trim())
    if (filters.remote) params.set('remote', 'true')
    if (filters.level) params.set('level', filters.level)
    if (filters.type) params.set('type', filters.type)
    try {
      setData(await api.get<PageResult<JobSummary>>(`/jobs?${params.toString()}`, { auth: false }))
    } catch (err) {
      setError(errorMessage(err))
    } finally {
      setLoading(false)
    }
  }, [filters, page])

  React.useEffect(() => { void load() }, [load])

  function applyFilters(e: React.FormEvent) {
    e.preventDefault()
    setPage(0)
    setFilters({ ...draft })
  }

  function reset() {
    setDraft(EMPTY)
    setFilters(EMPTY)
    setPage(0)
  }

  return (
    <div>
      <PageHeader title="Find jobs" description="Search published jobs and preview how your primary resume matches before applying." />

      <form onSubmit={applyFilters} className="surface mb-6 grid gap-3 p-4 sm:grid-cols-2 lg:grid-cols-6">
        <Field label="Keywords" htmlFor="f-q" className="lg:col-span-2">
          <Input id="f-q" value={draft.q} onChange={(e) => setDraft({ ...draft, q: e.target.value })} placeholder="Title, company or skill" />
        </Field>
        <Field label="Location" htmlFor="f-location">
          <Input id="f-location" value={draft.location} onChange={(e) => setDraft({ ...draft, location: e.target.value })} placeholder="City or country" />
        </Field>
        <Field label="Experience level" htmlFor="f-level">
          <Select id="f-level" value={draft.level} onChange={(e) => setDraft({ ...draft, level: e.target.value })}>
            <option value="">Any level</option>
            <option value="INTERN">Intern</option>
            <option value="JUNIOR">Junior</option>
            <option value="MID">Mid</option>
            <option value="SENIOR">Senior</option>
            <option value="LEAD">Lead</option>
          </Select>
        </Field>
        <Field label="Employment type" htmlFor="f-type">
          <Select id="f-type" value={draft.type} onChange={(e) => setDraft({ ...draft, type: e.target.value })}>
            <option value="">Any type</option>
            <option value="FULL_TIME">Full time</option>
            <option value="PART_TIME">Part time</option>
            <option value="CONTRACT">Contract</option>
            <option value="INTERNSHIP">Internship</option>
          </Select>
        </Field>
        <Field label="Sort" htmlFor="f-sort">
          <Select id="f-sort" value={draft.sort} onChange={(e) => setDraft({ ...draft, sort: e.target.value })}>
            <option value="newest">Newest</option>
            <option value="oldest">Oldest</option>
            <option value="title">Title A–Z</option>
          </Select>
        </Field>
        <div className="flex flex-wrap items-center gap-3 sm:col-span-2 lg:col-span-6">
          <label className="flex items-center gap-2 text-sm">
            <input type="checkbox" checked={draft.remote} onChange={(e) => setDraft({ ...draft, remote: e.target.checked })} className="h-4 w-4 accent-[hsl(var(--primary))]" />
            Remote only
          </label>
          <div className="flex-1" />
          <Button type="button" variant="ghost" onClick={reset}>Reset</Button>
          <Button type="submit"><Search /> Search</Button>
        </div>
      </form>

      {loading ? (
        <div className="space-y-3">{[0, 1, 2].map((i) => <Skeleton key={i} className="h-32" />)}</div>
      ) : error ? (
        <EmptyState icon={<Briefcase className="h-4 w-4" />} title="Could not load jobs" description={error} action={<Button variant="outline" onClick={() => void load()}>Retry</Button>} />
      ) : !data || data.content.length === 0 ? (
        <EmptyState icon={<Briefcase className="h-4 w-4" />} title="No jobs match your filters" description="Try fewer filters or different keywords." action={<Button variant="outline" onClick={reset}>Clear filters</Button>} />
      ) : (
        <>
          <p className="mb-3 text-xs text-muted-foreground">{data.totalElements} published {data.totalElements === 1 ? 'job' : 'jobs'}</p>
          <div className="space-y-3">
            {data.content.map((job) => (
              <Link key={job.id} to={`/candidate/jobs/${job.id}`} className="surface block p-4 transition-colors hover:border-primary/40">
                <div className="flex flex-col gap-2 sm:flex-row sm:items-start sm:justify-between">
                  <div className="min-w-0">
                    <h2 className="text-base font-semibold">{job.title}</h2>
                    <p className="mt-0.5 flex flex-wrap items-center gap-x-2 gap-y-1 text-sm text-muted-foreground">
                      <span className="font-medium text-foreground/80">{job.company}</span>
                      {job.location && <span className="inline-flex items-center gap-1"><MapPin className="h-3.5 w-3.5" />{job.location}</span>}
                      {job.remote && <Badge variant="accent">Remote</Badge>}
                    </p>
                  </div>
                  <div className="flex shrink-0 flex-wrap gap-1.5">
                    <Badge variant="secondary">{job.employmentType.replace('_', ' ').toLowerCase()}</Badge>
                    <Badge variant="outline">{job.experienceLevel}</Badge>
                  </div>
                </div>
                {!!job.skills?.length && (
                  <div className="mt-3 flex flex-wrap gap-1.5">
                    {job.skills.slice(0, 8).map((s) => <SkillChip key={s} name={s} tone="muted" />)}
                    {job.skills.length > 8 && <span className="text-xs text-muted-foreground">+{job.skills.length - 8} more</span>}
                  </div>
                )}
                <p className="mt-3 text-xs text-muted-foreground">
                  {job.publishedAt ? `Published ${formatDate(job.publishedAt)} · ${relativeTime(job.publishedAt)}` : `Posted ${formatDate(job.createdAt)}`}
                </p>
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
