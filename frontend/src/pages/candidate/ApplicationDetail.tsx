import * as React from 'react'
import { Link, useParams } from 'react-router-dom'
import { CalendarClock, ClipboardList, Flag, Video } from 'lucide-react'
import { api, errorMessage } from '@/lib/api'
import { formatDate } from '@/lib/utils'
import type { ApplicationRow, InterviewRow } from '@/lib/types'
import { Button } from '@/components/ui/button'
import { Badge } from '@/components/ui/badge'
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card'
import { Dialog, EmptyState, Skeleton } from '@/components/ui/feedback'
import { useToast } from '@/components/ui/toast'
import { BackLink, MatchExplanation, MatchScoreBadge, PageHeader, StatusBadge } from '@/components/shared'
import { ReportDialog } from '@/components/ReportDialog'

export default function CandidateApplicationDetail() {
  const { id } = useParams<{ id: string }>()
  const toast = useToast()
  const [app, setApp] = React.useState<ApplicationRow | null>(null)
  const [interviews, setInterviews] = React.useState<InterviewRow[]>([])
  const [loading, setLoading] = React.useState(true)
  const [error, setError] = React.useState<string | null>(null)
  const [confirmWithdraw, setConfirmWithdraw] = React.useState(false)
  const [busy, setBusy] = React.useState(false)
  const [reportOpen, setReportOpen] = React.useState(false)

  const load = React.useCallback(async () => {
    if (!id) return
    setLoading(true)
    setError(null)
    try {
      const [a, iv] = await Promise.all([
        api.get<ApplicationRow>(`/applications/${id}`),
        api.get<InterviewRow[]>(`/applications/${id}/interviews`).catch(() => []),
      ])
      setApp(a)
      setInterviews(iv)
    } catch (err) {
      setError(errorMessage(err))
    } finally {
      setLoading(false)
    }
  }, [id])

  React.useEffect(() => { void load() }, [load])

  async function withdraw() {
    if (!id) return
    setBusy(true)
    try {
      await api.post(`/applications/${id}/withdraw`, {})
      toast.success('Application withdrawn')
      setConfirmWithdraw(false)
      await load()
    } catch (err) {
      toast.error('Could not withdraw', errorMessage(err))
    } finally {
      setBusy(false)
    }
  }

  if (loading) return <div className="space-y-4"><Skeleton className="h-8 w-48" /><Skeleton className="h-40" /><Skeleton className="h-48" /></div>
  if (error || !app) {
    return (
      <div>
        <BackLink to="/candidate/applications">Back to applications</BackLink>
        <EmptyState icon={<ClipboardList className="h-4 w-4" />} title="Application not available" description={error ?? 'It may have been removed.'} />
      </div>
    )
  }

  const canWithdraw = app.status === 'APPLIED' || app.status === 'UNDER_REVIEW'

  return (
    <div>
      <BackLink to="/candidate/applications">Back to applications</BackLink>
      <PageHeader
        title={app.job.title}
        description={`${app.job.company}${app.job.location ? ` · ${app.job.location}` : ''} · Applied ${formatDate(app.createdAt, true)}`}
        actions={
          <>
            <Button variant="ghost" size="sm" onClick={() => setReportOpen(true)}><Flag /> Report</Button>
            {canWithdraw && <Button variant="outline" onClick={() => setConfirmWithdraw(true)}>Withdraw application</Button>}
          </>
        }
      />

      <div className="mb-5 flex flex-wrap items-center gap-2">
        <StatusBadge status={app.status} />
        <MatchScoreBadge score={app.matchScore} />
        <Link to={`/candidate/jobs/${app.job.id}`} className="text-sm text-primary hover:underline">View job posting →</Link>
      </div>

      <div className="grid gap-6 lg:grid-cols-3">
        <div className="space-y-6 lg:col-span-2">
          {app.match && (
            <Card>
              <CardHeader><CardTitle>Match explanation</CardTitle></CardHeader>
              <CardContent><MatchExplanation match={app.match} /></CardContent>
            </Card>
          )}

          {app.coverLetter && (
            <Card>
              <CardHeader><CardTitle>Your cover letter</CardTitle></CardHeader>
              <CardContent><p className="whitespace-pre-line text-sm leading-relaxed text-muted-foreground">{app.coverLetter}</p></CardContent>
            </Card>
          )}

          <Card>
            <CardHeader><CardTitle>Application history</CardTitle></CardHeader>
            <CardContent>
              {!app.history?.length ? (
                <p className="text-sm text-muted-foreground">No stage changes recorded yet.</p>
              ) : (
                <ol className="relative space-y-4 border-l pl-5">
                  {app.history.map((h) => (
                    <li key={h.id} className="relative">
                      <span className="absolute -left-[1.6rem] top-1 h-2.5 w-2.5 rounded-full border-2 border-background bg-primary" />
                      <div className="flex flex-wrap items-center gap-2">
                        <StatusBadge status={h.toStatus} />
                        <span className="text-xs text-muted-foreground">{formatDate(h.createdAt, true)}</span>
                      </div>
                      {h.note && <p className="mt-1 text-sm text-muted-foreground">{h.note}</p>}
                    </li>
                  ))}
                </ol>
              )}
            </CardContent>
          </Card>
        </div>

        <div className="space-y-6">
          <Card>
            <CardHeader><CardTitle>Resume used</CardTitle></CardHeader>
            <CardContent>
              <p className="text-sm font-medium break-all">{app.resume.fileName}</p>
              <Link to="/candidate/resumes" className="mt-2 inline-flex text-xs text-primary hover:underline">Manage resumes →</Link>
            </CardContent>
          </Card>

          <Card>
            <CardHeader><CardTitle>Interviews</CardTitle></CardHeader>
            <CardContent>
              {interviews.length === 0 ? (
                <p className="text-sm text-muted-foreground">No interviews scheduled for this application.</p>
              ) : (
                <ul className="space-y-3">
                  {interviews.map((i) => (
                    <li key={i.id} className="rounded-lg border p-3">
                      <div className="flex items-center justify-between gap-2">
                        <span className="inline-flex items-center gap-1.5 text-sm font-medium"><CalendarClock className="h-4 w-4 text-muted-foreground" />{formatDate(i.scheduledAt, true)}</span>
                        <StatusBadge status={i.status} />
                      </div>
                      <p className="mt-1 flex flex-wrap items-center gap-2 text-xs text-muted-foreground">
                        <Badge variant="outline">{i.mode}</Badge>{i.durationMinutes} minutes
                      </p>
                      {i.locationOrLink && <p className="mt-1.5 text-xs break-all text-muted-foreground">{i.locationOrLink}</p>}
                      {i.notes && <p className="mt-1.5 text-xs text-muted-foreground">{i.notes}</p>}
                      {i.mode === 'VIDEO' && i.status === 'SCHEDULED' && <Video className="mt-2 h-4 w-4 text-muted-foreground" aria-hidden />}
                    </li>
                  ))}
                </ul>
              )}
            </CardContent>
          </Card>
        </div>
      </div>

      <Dialog
        open={confirmWithdraw}
        onClose={() => setConfirmWithdraw(false)}
        title="Withdraw this application?"
        description="The recruiter will be notified. You cannot re-apply to the same job with this account."
        footer={
          <>
            <Button variant="outline" onClick={() => setConfirmWithdraw(false)}>Keep application</Button>
            <Button variant="destructive" loading={busy} onClick={() => void withdraw()}>Withdraw</Button>
          </>
        }
      />
      <ReportDialog open={reportOpen} onClose={() => setReportOpen(false)} applicationId={app.id} />
    </div>
  )
}
