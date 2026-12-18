import * as React from 'react'
import { useParams } from 'react-router-dom'
import { CalendarPlus, CheckCheck, ClipboardList, Flag, RefreshCw, XCircle } from 'lucide-react'
import { api, errorMessage } from '@/lib/api'
import { formatDate, humanize, parseDate } from '@/lib/utils'
import type { ApplicationRow, InterviewRow } from '@/lib/types'
import { Button } from '@/components/ui/button'
import { Badge } from '@/components/ui/badge'
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card'
import { Dialog, EmptyState, Skeleton } from '@/components/ui/feedback'
import { Field, Input, Select, Textarea } from '@/components/ui/form'
import { useToast } from '@/components/ui/toast'
import { BackLink, MatchExplanation, MatchScoreBadge, PageHeader, SkillChip, StatusBadge } from '@/components/shared'
import { ReportDialog } from '@/components/ReportDialog'

function defaultDateTime(): string {
  const d = new Date(Date.now() + 24 * 3600 * 1000)
  d.setMinutes(0, 0, 0)
  const pad = (n: number) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}T${pad(d.getHours())}:${pad(d.getMinutes())}`
}

export default function ApplicationReview() {
  const { id } = useParams<{ id: string }>()
  const toast = useToast()
  const [app, setApp] = React.useState<ApplicationRow | null>(null)
  const [interviews, setInterviews] = React.useState<InterviewRow[]>([])
  const [loading, setLoading] = React.useState(true)
  const [error, setError] = React.useState<string | null>(null)
  const [busy, setBusy] = React.useState<string | null>(null)
  const [nextStatus, setNextStatus] = React.useState('')
  const [statusNote, setStatusNote] = React.useState('')

  const [scheduleOpen, setScheduleOpen] = React.useState(false)
  const [scheduledAt, setScheduledAt] = React.useState(defaultDateTime())
  const [duration, setDuration] = React.useState('45')
  const [mode, setMode] = React.useState('VIDEO')
  const [locationOrLink, setLocationOrLink] = React.useState('')
  const [interviewNotes, setInterviewNotes] = React.useState('')
  const [reportOpen, setReportOpen] = React.useState(false)

  const load = React.useCallback(async () => {
    if (!id) return
    setLoading(true)
    setError(null)
    try {
      const [a, iv] = await Promise.all([
        api.get<ApplicationRow>(`/recruiter/applications/${id}`),
        api.get<InterviewRow[]>(`/applications/${id}/interviews`).catch(() => []),
      ])
      setApp(a)
      setInterviews(iv)
      const allowed = a.allowedNextStatuses ?? []
      setNextStatus(allowed.length > 0 ? allowed[0] : '')
    } catch (err) {
      setError(errorMessage(err))
    } finally {
      setLoading(false)
    }
  }, [id])

  React.useEffect(() => { void load() }, [load])

  async function changeStatus() {
    if (!id || !nextStatus) return
    setBusy('status')
    try {
      await api.patch(`/recruiter/applications/${id}/status`, { status: nextStatus, note: statusNote.trim() || null })
      toast.success('Stage updated', `Moved to ${humanize(nextStatus)}`)
      setStatusNote('')
      await load()
    } catch (err) {
      toast.error('Could not change stage', errorMessage(err))
    } finally {
      setBusy(null)
    }
  }

  async function rematch() {
    if (!id) return
    setBusy('rematch')
    try {
      await api.post(`/recruiter/applications/${id}/rematch`)
      toast.success('Match recomputed')
      await load()
    } catch (err) {
      toast.error('Could not recompute match', errorMessage(err))
    } finally {
      setBusy(null)
    }
  }

  async function scheduleInterview(e: React.FormEvent) {
    e.preventDefault()
    if (!id) return
    const parsed = parseDate(scheduledAt)
    if (!parsed) { toast.error('Choose a date and time'); return }
    setBusy('schedule')
    try {
      await api.post(`/recruiter/applications/${id}/interviews`, {
        scheduledAt: parsed.toISOString(),
        durationMinutes: Number(duration) || 45,
        mode,
        locationOrLink: locationOrLink.trim() || null,
        notes: interviewNotes.trim() || null,
      })
      toast.success('Interview scheduled', 'The candidate was notified.')
      setScheduleOpen(false)
      setLocationOrLink('')
      setInterviewNotes('')
      await load()
    } catch (err) {
      toast.error('Could not schedule interview', errorMessage(err))
    } finally {
      setBusy(null)
    }
  }

  async function interviewAction(interviewId: string, action: 'complete' | 'cancel') {
    setBusy(interviewId)
    try {
      await api.post(`/recruiter/interviews/${interviewId}/${action}`)
      toast.success(action === 'complete' ? 'Interview marked as completed' : 'Interview cancelled')
      await load()
    } catch (err) {
      toast.error('Could not update interview', errorMessage(err))
    } finally {
      setBusy(null)
    }
  }

  if (loading) return <div className="space-y-4"><Skeleton className="h-8 w-56" /><Skeleton className="h-48" /><Skeleton className="h-56" /></div>
  if (error || !app) {
    return (
      <div>
        <BackLink to="/recruiter/jobs">Back to my jobs</BackLink>
        <EmptyState icon={<ClipboardList className="h-4 w-4" />} title="Application not available" description={error ?? 'You can only view applications for your own jobs.'} />
      </div>
    )
  }

  const allowed = app.allowedNextStatuses ?? []
  const canSchedule = ['SHORTLISTED', 'INTERVIEW_SCHEDULED', 'INTERVIEW_COMPLETED'].includes(app.status)
  const parsed = app.parsedResume

  return (
    <div>
      <BackLink to={`/recruiter/jobs/${app.job.id}/applicants`}>Back to applicants</BackLink>
      <PageHeader
        title={app.candidate.fullName}
        description={`${app.job.title} · ${app.job.company} · Applied ${formatDate(app.createdAt, true)}`}
        actions={
          <>
            <Button variant="ghost" size="sm" onClick={() => setReportOpen(true)}><Flag /> Report</Button>
            <Button variant="outline" loading={busy === 'rematch'} onClick={() => void rematch()}><RefreshCw /> Recompute match</Button>
            {canSchedule && <Button onClick={() => setScheduleOpen(true)}><CalendarPlus /> Schedule interview</Button>}
          </>
        }
      />

      <div className="mb-5 flex flex-wrap items-center gap-2">
        <StatusBadge status={app.status} />
        <MatchScoreBadge score={app.matchScore} />
        <span className="text-sm text-muted-foreground">{app.candidate.email}</span>
      </div>

      <div className="grid gap-6 lg:grid-cols-3">
        <div className="space-y-6 lg:col-span-2">
          <Card>
            <CardHeader><CardTitle>Stage and decision</CardTitle></CardHeader>
            <CardContent className="space-y-4">
              {allowed.length === 0 ? (
                <p className="text-sm text-muted-foreground">This application is in a final stage. No further stage changes are possible.</p>
              ) : (
                <div className="grid gap-3 sm:grid-cols-[1fr_1.4fr_auto] sm:items-end">
                  <Field label="Move to stage" htmlFor="next-status">
                    <Select id="next-status" value={nextStatus} onChange={(e) => setNextStatus(e.target.value)}>
                      {allowed.map((s) => <option key={s} value={s}>{humanize(s)}</option>)}
                    </Select>
                  </Field>
                  <Field label="Note (optional, shown to candidate)" htmlFor="status-note">
                    <Input id="status-note" value={statusNote} onChange={(e) => setStatusNote(e.target.value)} maxLength={1000} placeholder="Short reason or next step" />
                  </Field>
                  <Button loading={busy === 'status'} disabled={!nextStatus} onClick={() => void changeStatus()}>Update stage</Button>
                </div>
              )}
              <p className="text-xs text-muted-foreground">
                Every stage change is recorded in the audit log and notifies the candidate. Rejecting is always a manual decision by you.
              </p>
            </CardContent>
          </Card>

          <Card>
            <CardHeader><CardTitle>Match explanation</CardTitle></CardHeader>
            <CardContent>
              {app.match ? (
                <MatchExplanation match={app.match} />
              ) : (
                <EmptyState
                  icon={<ClipboardList className="h-4 w-4" />}
                  title="No match result yet"
                  description="Recompute the match to compare this resume with the job skills."
                  action={<Button onClick={() => void rematch()} loading={busy === 'rematch'}>Recompute match</Button>}
                />
              )}
            </CardContent>
          </Card>

          {app.coverLetter && (
            <Card>
              <CardHeader><CardTitle>Cover letter</CardTitle></CardHeader>
              <CardContent><p className="whitespace-pre-line text-sm leading-relaxed text-muted-foreground">{app.coverLetter}</p></CardContent>
            </Card>
          )}

          <Card>
            <CardHeader><CardTitle>Parsed resume</CardTitle></CardHeader>
            <CardContent className="space-y-4 text-sm">
              {!parsed ? (
                <p className="text-muted-foreground">No structured resume data is available.</p>
              ) : (
                <>
                  {!!parsed.skills?.length && (
                    <div>
                      <p className="mb-1.5 text-xs font-medium uppercase tracking-wide text-muted-foreground">Skills detected</p>
                      <div className="flex flex-wrap gap-1.5">{parsed.skills.map((s) => <SkillChip key={s} name={s} />)}</div>
                    </div>
                  )}
                  {parsed.summary && <p className="leading-relaxed text-muted-foreground">{parsed.summary}</p>}
                  {!!parsed.experience?.length && (
                    <div>
                      <p className="mb-1.5 text-xs font-medium uppercase tracking-wide text-muted-foreground">Experience</p>
                      <ul className="space-y-2">
                        {parsed.experience.map((e, i) => (
                          <li key={i}>
                            <span className="font-medium">{[e.title, e.company].filter(Boolean).join(' · ') || 'Experience'}</span>
                            {(e.start_date || e.end_date) && <span className="text-xs text-muted-foreground"> · {[e.start_date, e.end_date].filter(Boolean).join(' – ')}</span>}
                          </li>
                        ))}
                      </ul>
                    </div>
                  )}
                  {!!parsed.education?.length && (
                    <div>
                      <p className="mb-1.5 text-xs font-medium uppercase tracking-wide text-muted-foreground">Education</p>
                      <ul className="space-y-1">
                        {parsed.education.map((e, i) => (
                          <li key={i}>{[e.degree, e.institution].filter(Boolean).join(' · ')}</li>
                        ))}
                      </ul>
                    </div>
                  )}
                </>
              )}
              {app.resumeText && (
                <details className="rounded-md border p-3">
                  <summary className="cursor-pointer text-xs font-medium">Show extracted resume text ({app.resume.fileName})</summary>
                  <pre className="mt-3 max-h-80 overflow-y-auto whitespace-pre-wrap break-words font-sans text-xs leading-relaxed text-muted-foreground scrollbar-thin">{app.resumeText}</pre>
                </details>
              )}
            </CardContent>
          </Card>
        </div>

        <div className="space-y-6">
          <Card>
            <CardHeader><CardTitle>Interviews</CardTitle></CardHeader>
            <CardContent className="space-y-3">
              {interviews.length === 0 ? (
                <p className="text-sm text-muted-foreground">No interviews scheduled yet.</p>
              ) : (
                interviews.map((i) => (
                  <div key={i.id} className="rounded-lg border p-3">
                    <div className="flex items-center justify-between gap-2">
                      <span className="text-sm font-medium">{formatDate(i.scheduledAt, true)}</span>
                      <StatusBadge status={i.status} />
                    </div>
                    <p className="mt-1 text-xs text-muted-foreground"><Badge variant="outline">{i.mode}</Badge> {i.durationMinutes} minutes</p>
                    {i.locationOrLink && <p className="mt-1.5 text-xs break-all text-muted-foreground">{i.locationOrLink}</p>}
                    {i.notes && <p className="mt-1.5 text-xs text-muted-foreground">{i.notes}</p>}
                    {i.status === 'SCHEDULED' && (
                      <div className="mt-3 flex flex-wrap gap-2">
                        <Button size="sm" variant="outline" loading={busy === i.id} onClick={() => void interviewAction(i.id, 'complete')}><CheckCheck /> Complete</Button>
                        <Button size="sm" variant="ghost" className="text-destructive hover:bg-destructive/10 hover:text-destructive" loading={busy === i.id} onClick={() => void interviewAction(i.id, 'cancel')}><XCircle /> Cancel</Button>
                      </div>
                    )}
                  </div>
                ))
              )}
              {canSchedule && (
                <Button variant="outline" className="w-full" onClick={() => setScheduleOpen(true)}><CalendarPlus /> Schedule interview</Button>
              )}
            </CardContent>
          </Card>

          <Card>
            <CardHeader><CardTitle>Stage history</CardTitle></CardHeader>
            <CardContent>
              {!app.history?.length ? (
                <p className="text-sm text-muted-foreground">No history recorded.</p>
              ) : (
                <ol className="relative space-y-4 border-l pl-5">
                  {app.history.map((h) => (
                    <li key={h.id} className="relative">
                      <span className="absolute -left-[1.6rem] top-1 h-2.5 w-2.5 rounded-full border-2 border-background bg-primary" />
                      <div className="flex flex-wrap items-center gap-2">
                        <StatusBadge status={h.toStatus} />
                        <span className="text-xs text-muted-foreground">{formatDate(h.createdAt, true)}</span>
                      </div>
                      {h.note && <p className="mt-1 text-xs text-muted-foreground">{h.note}</p>}
                    </li>
                  ))}
                </ol>
              )}
            </CardContent>
          </Card>

          <Card>
            <CardHeader><CardTitle>Resume used</CardTitle></CardHeader>
            <CardContent>
              <p className="text-sm font-medium break-all">{app.resume.fileName}</p>
              <p className="mt-1 text-xs text-muted-foreground">The candidate owns this file. It is shown to you only for this application.</p>
            </CardContent>
          </Card>
        </div>
      </div>

      <Dialog
        open={scheduleOpen}
        onClose={() => setScheduleOpen(false)}
        title="Schedule an interview"
        description="The candidate gets a notification with the time and details. The stage moves to Interview scheduled."
        footer={
          <>
            <Button variant="outline" onClick={() => setScheduleOpen(false)}>Cancel</Button>
            <Button loading={busy === 'schedule'} onClick={(e) => void scheduleInterview(e)}><CalendarPlus /> Schedule</Button>
          </>
        }
      >
        <form onSubmit={scheduleInterview} className="space-y-4">
          <div className="grid gap-4 sm:grid-cols-2">
            <Field label="Date and time" htmlFor="iv-when">
              <Input id="iv-when" type="datetime-local" value={scheduledAt} onChange={(e) => setScheduledAt(e.target.value)} required />
            </Field>
            <Field label="Duration (minutes)" htmlFor="iv-duration">
              <Input id="iv-duration" type="number" min={15} max={240} value={duration} onChange={(e) => setDuration(e.target.value)} required />
            </Field>
            <Field label="Mode" htmlFor="iv-mode">
              <Select id="iv-mode" value={mode} onChange={(e) => setMode(e.target.value)}>
                <option value="VIDEO">Video call</option>
                <option value="PHONE">Phone</option>
                <option value="ONSITE">On site</option>
              </Select>
            </Field>
            <Field label="Location or link" htmlFor="iv-link">
              <Input id="iv-link" value={locationOrLink} onChange={(e) => setLocationOrLink(e.target.value)} maxLength={500} placeholder="https://meet.example.com/…" />
            </Field>
          </div>
          <Field label="Notes for the candidate (optional)" htmlFor="iv-notes">
            <Textarea id="iv-notes" value={interviewNotes} onChange={(e) => setInterviewNotes(e.target.value)} maxLength={2000} placeholder="What to prepare, who they will meet" />
          </Field>
        </form>
      </Dialog>

      <ReportDialog open={reportOpen} onClose={() => setReportOpen(false)} applicationId={app.id} />
    </div>
  )
}
