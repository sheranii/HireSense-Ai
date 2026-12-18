import * as React from 'react'
import { Link, useNavigate, useParams } from 'react-router-dom'
import { Briefcase, Flag, MapPin, Send } from 'lucide-react'
import { api, ApiError, errorMessage } from '@/lib/api'
import { formatDate } from '@/lib/utils'
import type { JobDetail as JobDetailType, MatchResult, Resume } from '@/lib/types'
import { Button } from '@/components/ui/button'
import { Badge } from '@/components/ui/badge'
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card'
import { EmptyState, Skeleton } from '@/components/ui/feedback'
import { Field, Select, Textarea } from '@/components/ui/form'
import { useToast } from '@/components/ui/toast'
import { BackLink, MatchExplanation, PageHeader, SkillChip, StatusBadge } from '@/components/shared'
import { ReportDialog } from '@/components/ReportDialog'

function salary(job: JobDetailType) {
  if (job.minSalary == null && job.maxSalary == null) return null
  const fmt = (n: number) => n.toLocaleString()
  const cur = job.currency || 'USD'
  if (job.minSalary != null && job.maxSalary != null) return `${cur} ${fmt(job.minSalary)} – ${fmt(job.maxSalary)}`
  return job.minSalary != null ? `${cur} ${fmt(job.minSalary)}+` : `Up to ${cur} ${fmt(job.maxSalary!)}`
}

export default function CandidateJobDetail() {
  const { id } = useParams<{ id: string }>()
  const navigate = useNavigate()
  const toast = useToast()
  const [job, setJob] = React.useState<JobDetailType | null>(null)
  const [loading, setLoading] = React.useState(true)
  const [error, setError] = React.useState<string | null>(null)

  const [match, setMatch] = React.useState<MatchResult | null>(null)
  const [matchLoading, setMatchLoading] = React.useState(true)
  const [matchError, setMatchError] = React.useState<string | null>(null)

  const [resumes, setResumes] = React.useState<Resume[]>([])
  const [resumeId, setResumeId] = React.useState('')
  const [coverLetter, setCoverLetter] = React.useState('')
  const [applying, setApplying] = React.useState(false)
  const [applyError, setApplyError] = React.useState<string | null>(null)
  const [reportOpen, setReportOpen] = React.useState(false)

  React.useEffect(() => {
    if (!id) return
    let cancelled = false
    setLoading(true)
    api.get<JobDetailType>(`/jobs/${id}`, { auth: false })
      .then((j) => { if (!cancelled) setJob(j) })
      .catch((err) => { if (!cancelled) setError(errorMessage(err)) })
      .finally(() => { if (!cancelled) setLoading(false) })

    setMatchLoading(true)
    api.get<MatchResult>(`/jobs/${id}/match-preview`)
      .then((m) => { if (!cancelled) setMatch(m) })
      .catch((err) => { if (!cancelled) setMatchError(errorMessage(err)) })
      .finally(() => { if (!cancelled) setMatchLoading(false) })

    api.get<Resume[]>('/resumes')
      .then((list) => {
        if (cancelled) return
        setResumes(list)
        const primary = list.find((r) => r.isPrimary) ?? list[0]
        if (primary) setResumeId(primary.id)
      })
      .catch(() => undefined)

    return () => { cancelled = true }
  }, [id])

  const alreadyApplied = applyError?.toLowerCase().includes('already applied') ?? false
  const needsResume = matchError?.toLowerCase().includes('upload a resume') ?? false

  async function apply(e: React.FormEvent) {
    e.preventDefault()
    if (!id) return
    setApplyError(null)
    if (!resumeId) { setApplyError('Select a resume to apply with.'); return }
    setApplying(true)
    try {
      const created = await api.post<{ id: string }>('/applications', { jobId: id, resumeId, coverLetter: coverLetter.trim() || null })
      toast.success('Application submitted', 'The recruiter will review your application.')
      navigate(`/candidate/applications/${created.id}`)
    } catch (err) {
      if (err instanceof ApiError && err.status === 409) setApplyError('You have already applied to this job.')
      else setApplyError(errorMessage(err))
    } finally {
      setApplying(false)
    }
  }

  if (loading) return <div className="space-y-4"><Skeleton className="h-8 w-64" /><Skeleton className="h-64" /><Skeleton className="h-40" /></div>
  if (error || !job) {
    return (
      <div>
        <BackLink to="/candidate/jobs">Back to jobs</BackLink>
        <EmptyState icon={<Briefcase className="h-4 w-4" />} title="Job not available" description={error ?? 'This job may be closed or removed.'} action={<Button variant="outline" onClick={() => navigate('/candidate/jobs')}>Back to jobs</Button>} />
      </div>
    )
  }

  return (
    <div>
      <BackLink to="/candidate/jobs">Back to jobs</BackLink>
      <PageHeader
        title={job.title}
        description={`${job.company}${job.location ? ` · ${job.location}` : ''}${job.remote ? ' · Remote' : ''}`}
        actions={
          <>
            <Button variant="ghost" size="sm" onClick={() => setReportOpen(true)}><Flag /> Report job</Button>
          </>
        }
      />

      <div className="grid gap-6 lg:grid-cols-3">
        <div className="space-y-6 lg:col-span-2">
          <Card>
            <CardHeader><CardTitle>About this role</CardTitle></CardHeader>
            <CardContent className="space-y-4">
              <div className="flex flex-wrap gap-1.5">
                <Badge variant="secondary">{job.employmentType.replace('_', ' ').toLowerCase()}</Badge>
                <Badge variant="outline">{job.experienceLevel}</Badge>
                {job.remote && <Badge variant="accent">Remote</Badge>}
                {job.status !== 'PUBLISHED' && <StatusBadge status={job.status} />}
              </div>
              <div className="flex flex-wrap gap-x-5 gap-y-1 text-sm text-muted-foreground">
                {job.location && <span className="inline-flex items-center gap-1.5"><MapPin className="h-3.5 w-3.5" />{job.location}</span>}
                {salary(job) && <span>{salary(job)}</span>}
                {job.publishedAt && <span>Published {formatDate(job.publishedAt)}</span>}
              </div>
              <p className="whitespace-pre-line text-sm leading-relaxed">{job.description}</p>
              {job.responsibilities && (
                <div>
                  <p className="mb-1.5 text-xs font-medium uppercase tracking-wide text-muted-foreground">Responsibilities</p>
                  <p className="whitespace-pre-line text-sm leading-relaxed text-muted-foreground">{job.responsibilities}</p>
                </div>
              )}
            </CardContent>
          </Card>

          <Card>
            <CardHeader><CardTitle>Skills for this role</CardTitle></CardHeader>
            <CardContent>
              <div className="flex flex-wrap gap-1.5">
                {job.skills?.map((s) => (
                  <SkillChip key={s.name} name={`${s.name}${s.required ? ' *' : ''}`} tone={s.required ? 'default' : 'muted'} title={`${s.required ? 'Required' : 'Preferred'} · weight ${s.weight}`} />
                ))}
              </div>
              <p className="mt-3 text-xs text-muted-foreground">* Required skill. Higher weights count more in the match score.</p>
            </CardContent>
          </Card>

          <Card>
            <CardHeader><CardTitle>Your match with your primary resume</CardTitle></CardHeader>
            <CardContent>
              {matchLoading ? (
                <Skeleton className="h-48" />
              ) : match ? (
                <MatchExplanation match={match} />
              ) : needsResume ? (
                <EmptyState
                  icon={<Briefcase className="h-4 w-4" />}
                  title="Upload a resume to see your match"
                  description="Your match preview uses your primary resume. Upload one and set it as primary."
                  action={<Link to="/candidate/resumes"><Button size="sm">Upload a resume</Button></Link>}
                />
              ) : (
                <p className="text-sm text-muted-foreground">{matchError ?? 'Match preview is not available.'}</p>
              )}
            </CardContent>
          </Card>
        </div>

        <div>
          <Card className="lg:sticky lg:top-24">
            <CardHeader><CardTitle>Apply to this job</CardTitle></CardHeader>
            <CardContent>
              {job.status !== 'PUBLISHED' ? (
                <p className="text-sm text-muted-foreground">This job is not accepting applications.</p>
              ) : resumes.length === 0 ? (
                <div className="space-y-3">
                  <p className="text-sm text-muted-foreground">Upload a resume before applying.</p>
                  <Link to="/candidate/resumes"><Button className="w-full">Upload a resume</Button></Link>
                </div>
              ) : (
                <form className="space-y-4" onSubmit={apply}>
                  <Field label="Resume" htmlFor="apply-resume" hint="The recruiter will see this resume and its match explanation.">
                    <Select id="apply-resume" value={resumeId} onChange={(e) => setResumeId(e.target.value)}>
                      {resumes.map((r) => (
                        <option key={r.id} value={r.id}>{r.fileName}{r.isPrimary ? ' (primary)' : ''}</option>
                      ))}
                    </Select>
                  </Field>
                  <Field label="Cover letter (optional)" htmlFor="apply-cover">
                    <Textarea id="apply-cover" maxLength={4000} value={coverLetter} onChange={(e) => setCoverLetter(e.target.value)} placeholder="Why are you a good fit for this role?" />
                  </Field>
                  {applyError && <p className="rounded-md border border-destructive/30 bg-destructive/10 px-3 py-2 text-xs text-destructive" role="alert">{applyError}</p>}
                  {alreadyApplied ? (
                    <Link to="/candidate/applications"><Button type="button" variant="outline" className="w-full">View my applications</Button></Link>
                  ) : (
                    <Button type="submit" className="w-full" loading={applying} disabled={!resumeId}><Send /> Apply now</Button>
                  )}
                  <p className="text-xs text-muted-foreground">A recruiter reviews every application. No automatic rejection or hiring takes place.</p>
                </form>
              )}
            </CardContent>
          </Card>
        </div>
      </div>

      <ReportDialog open={reportOpen} onClose={() => setReportOpen(false)} jobId={job.id} />
    </div>
  )
}
