import * as React from 'react'
import { useNavigate, useParams } from 'react-router-dom'
import { Download, FileText, Star, Trash2 } from 'lucide-react'
import { api, errorMessage } from '@/lib/api'
import { formatBytes, formatDate } from '@/lib/utils'
import { downloadWithAuth } from '@/lib/download'
import type { AnalysisDimension, ParsedResume, Resume, ResumeAnalysis } from '@/lib/types'
import { useToast } from '@/components/ui/toast'
import { Button } from '@/components/ui/button'
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card'
import { Badge } from '@/components/ui/badge'
import { Dialog, EmptyState, Progress } from '@/components/ui/feedback'
import { BackLink, PageHeader, PageSkeleton, ScoreRing, SkillChip, StatusBadge } from '@/components/shared'

function isDimension(v: unknown): v is AnalysisDimension {
  return typeof v === 'object' && v !== null && 'label' in v && 'score' in v
}

function formatLabel(key: string) {
  return key.replace(/_/g, ' ').replace(/^\w/, (c) => c.toUpperCase())
}

function AnalysisPanel({ analysis }: { analysis: ResumeAnalysis }) {
  const dims = Object.entries(analysis.breakdown ?? {}).filter(([, v]) => isDimension(v)) as [string, AnalysisDimension][]
  const engine = typeof analysis.breakdown?.engine === 'string' ? analysis.breakdown.engine : analysis.engine
  return (
    <div className="space-y-5">
      <div className="flex flex-wrap items-center gap-6">
        <ScoreRing score={analysis.atsScore} size={104} />
        <div className="min-w-0 flex-1 space-y-1">
          <p className="text-sm font-medium">ATS compatibility analysis</p>
          <p className="text-xs text-muted-foreground">
            Generated {formatDate(analysis.createdAt, true)}
            {engine && <> · Engine: <span className="font-medium text-foreground">{engine}</span></>}
          </p>
          <p className="text-xs text-muted-foreground">This score is an internal compatibility estimate for improvement. It is not a verified result from a commercial ATS and not a hiring decision.</p>
        </div>
      </div>

      {dims.length > 0 && (
        <div className="grid gap-3 sm:grid-cols-2">
          {dims.map(([key, d]) => (
            <div key={key} className="rounded-lg border p-4">
              <div className="flex items-center justify-between gap-2">
                <p className="text-sm font-medium">{d.label || formatLabel(key)}</p>
                <span className="text-xs font-semibold tabular-nums text-muted-foreground">{Math.round(d.score)} / {d.max}</span>
              </div>
              <Progress className="mt-2" value={d.score} max={d.max} tone={d.max > 0 && d.score / d.max >= 0.75 ? 'success' : d.max > 0 && d.score / d.max >= 0.5 ? 'warning' : 'destructive'} />
              {Array.isArray(d.notes) && d.notes.length > 0 && (
                <ul className="mt-2.5 list-disc space-y-1 pl-4 text-xs text-muted-foreground">
                  {d.notes.map((n, i) => <li key={i}>{n}</li>)}
                </ul>
              )}
            </div>
          ))}
        </div>
      )}

      {analysis.recommendations?.length > 0 && (
        <div className="space-y-2.5">
          <p className="text-xs font-medium uppercase tracking-wide text-muted-foreground">Recommendations</p>
          {analysis.recommendations.map((rec, i) => (
            <div key={i} className="rounded-lg border p-3.5">
              <div className="flex flex-wrap items-center justify-between gap-2">
                <p className="text-sm font-medium">{rec.title}</p>
                <Badge variant={rec.priority === 'HIGH' ? 'destructive' : rec.priority === 'MEDIUM' ? 'warning' : 'muted'}>{rec.priority}</Badge>
              </div>
              <p className="mt-1 text-sm text-muted-foreground">{rec.detail}</p>
            </div>
          ))}
        </div>
      )}
    </div>
  )
}

function ParsedPanel({ parsed }: { parsed: ParsedResume }) {
  return (
    <div className="space-y-5 text-sm">
      {(parsed.contact?.email || parsed.contact?.phone || (parsed.contact?.links?.length ?? 0) > 0) && (
        <div>
          <p className="mb-1.5 text-xs font-medium uppercase tracking-wide text-muted-foreground">Contact</p>
          <p className="text-muted-foreground">
            {[parsed.contact?.email, parsed.contact?.phone, ...(parsed.contact?.links ?? [])].filter(Boolean).join(' · ')}
          </p>
        </div>
      )}
      {parsed.summary && (
        <div>
          <p className="mb-1.5 text-xs font-medium uppercase tracking-wide text-muted-foreground">Summary</p>
          <p className="leading-relaxed text-muted-foreground">{parsed.summary}</p>
        </div>
      )}
      {!!parsed.skills?.length && (
        <div>
          <p className="mb-1.5 text-xs font-medium uppercase tracking-wide text-muted-foreground">Skills detected</p>
          <div className="flex flex-wrap gap-1.5">{parsed.skills.map((s) => <SkillChip key={s} name={s} />)}</div>
        </div>
      )}
      {!!parsed.experience?.length && (
        <div>
          <p className="mb-2 text-xs font-medium uppercase tracking-wide text-muted-foreground">Experience</p>
          <ul className="space-y-3">
            {parsed.experience.map((e, i) => (
              <li key={i} className="border-l-2 border-border pl-3">
                <p className="font-medium">{[e.title, e.company].filter(Boolean).join(' · ') || 'Experience'}</p>
                {(e.start_date || e.end_date) && <p className="text-xs text-muted-foreground">{[e.start_date, e.end_date].filter(Boolean).join(' – ')}</p>}
                {!!e.highlights?.length && (
                  <ul className="mt-1 list-disc space-y-0.5 pl-4 text-xs text-muted-foreground">
                    {e.highlights.slice(0, 4).map((h, j) => <li key={j}>{h}</li>)}
                  </ul>
                )}
              </li>
            ))}
          </ul>
        </div>
      )}
      {!!parsed.projects?.length && (
        <div>
          <p className="mb-2 text-xs font-medium uppercase tracking-wide text-muted-foreground">Projects</p>
          <ul className="space-y-2.5">
            {parsed.projects.map((p, i) => (
              <li key={i} className="rounded-md border p-3">
                <p className="font-medium">{p.name || `Project ${i + 1}`}</p>
                {p.description && <p className="mt-0.5 text-xs text-muted-foreground">{p.description}</p>}
                {!!p.technologies?.length && (
                  <div className="mt-1.5 flex flex-wrap gap-1.5">{p.technologies.map((t) => <SkillChip key={t} name={t} tone="muted" />)}</div>
                )}
              </li>
            ))}
          </ul>
        </div>
      )}
      {!!parsed.education?.length && (
        <div>
          <p className="mb-2 text-xs font-medium uppercase tracking-wide text-muted-foreground">Education</p>
          <ul className="space-y-1.5">
            {parsed.education.map((e, i) => (
              <li key={i}>
                <span className="font-medium">{[e.degree, e.institution].filter(Boolean).join(' · ')}</span>
                {(e.start_year || e.end_year) && <span className="text-xs text-muted-foreground"> ({[e.start_year, e.end_year].filter(Boolean).join(' – ')})</span>}
              </li>
            ))}
          </ul>
        </div>
      )}
      {!!parsed.certifications?.length && (
        <div>
          <p className="mb-1.5 text-xs font-medium uppercase tracking-wide text-muted-foreground">Certifications</p>
          <ul className="list-disc space-y-0.5 pl-4 text-muted-foreground">{parsed.certifications.map((c, i) => <li key={i}>{c}</li>)}</ul>
        </div>
      )}
      {!!parsed.achievements?.length && (
        <div>
          <p className="mb-1.5 text-xs font-medium uppercase tracking-wide text-muted-foreground">Achievements</p>
          <ul className="list-disc space-y-0.5 pl-4 text-muted-foreground">{parsed.achievements.map((c, i) => <li key={i}>{c}</li>)}</ul>
        </div>
      )}
    </div>
  )
}

export default function ResumeDetail() {
  const { id } = useParams<{ id: string }>()
  const navigate = useNavigate()
  const toast = useToast()
  const [resume, setResume] = React.useState<Resume | null>(null)
  const [loading, setLoading] = React.useState(true)
  const [error, setError] = React.useState<string | null>(null)
  const [busy, setBusy] = React.useState(false)
  const [confirmDelete, setConfirmDelete] = React.useState(false)

  const load = React.useCallback(async () => {
    if (!id) return
    setLoading(true)
    setError(null)
    try {
      setResume(await api.get<Resume>(`/resumes/${id}`))
    } catch (err) {
      setError(errorMessage(err))
    } finally {
      setLoading(false)
    }
  }, [id])

  React.useEffect(() => { void load() }, [load])

  async function analyze() {
    if (!id) return
    setBusy(true)
    try {
      await api.post(`/resumes/${id}/analyze`)
      toast.success('Analysis complete')
      await load()
    } catch (err) {
      toast.error('Analysis failed', errorMessage(err))
    } finally {
      setBusy(false)
    }
  }

  async function setPrimary() {
    if (!id) return
    setBusy(true)
    try {
      await api.post(`/resumes/${id}/primary`)
      toast.success('Primary resume updated')
      await load()
    } catch (err) {
      toast.error('Could not update primary resume', errorMessage(err))
    } finally {
      setBusy(false)
    }
  }

  async function download() {
    if (!resume) return
    try {
      await downloadWithAuth(`/resumes/${resume.id}/download`, resume.fileName)
    } catch (err) {
      toast.error('Download failed', errorMessage(err))
    }
  }

  async function remove() {
    if (!id) return
    setBusy(true)
    try {
      await api.delete(`/resumes/${id}`)
      toast.success('Resume deleted')
      navigate('/candidate/resumes', { replace: true })
    } catch (err) {
      toast.error('Delete failed', errorMessage(err))
      setBusy(false)
    }
  }

  if (loading) return <PageSkeleton />
  if (error || !resume) {
    return (
      <div>
        <BackLink to="/candidate/resumes">Back to resumes</BackLink>
        <EmptyState icon={<FileText className="h-4 w-4" />} title="Resume not available" description={error ?? 'It may have been deleted.'} action={<Button variant="outline" onClick={() => navigate('/candidate/resumes')}>Back to resumes</Button>} />
      </div>
    )
  }

  return (
    <div>
      <BackLink to="/candidate/resumes">Back to resumes</BackLink>
      <PageHeader
        title={resume.fileName}
        description={`${formatBytes(resume.fileSize)} · Uploaded ${formatDate(resume.createdAt)}`}
        actions={
          <>
            <Button variant="outline" onClick={() => void download()}><Download /> Download</Button>
            {!resume.isPrimary && <Button variant="outline" loading={busy} onClick={() => void setPrimary()}><Star /> Set primary</Button>}
            <Button loading={busy} onClick={() => void analyze()}>Re-run analysis</Button>
            <Button variant="ghost" className="text-destructive hover:bg-destructive/10 hover:text-destructive" onClick={() => setConfirmDelete(true)} aria-label="Delete resume"><Trash2 /></Button>
          </>
        }
      />
      <div className="mb-5 flex flex-wrap items-center gap-2">
        {resume.isPrimary && <Badge variant="accent">Primary resume</Badge>}
        {resume.hasText === false && <Badge variant="warning">No text extracted</Badge>}
      </div>

      <div className="space-y-6">
        {resume.latestAnalysis ? (
          <Card>
            <CardHeader><CardTitle>ATS analysis</CardTitle></CardHeader>
            <CardContent><AnalysisPanel analysis={resume.latestAnalysis} /></CardContent>
          </Card>
        ) : (
          <EmptyState
            icon={<FileText className="h-4 w-4" />}
            title="No analysis yet"
            description="Run the ATS compatibility analysis to see structure, keyword and readability feedback."
            action={<Button onClick={() => void analyze()} loading={busy}>Run analysis</Button>}
          />
        )}

        <Card>
          <CardHeader><CardTitle>Parsed resume data</CardTitle></CardHeader>
          <CardContent>
            {resume.parsedData ? <ParsedPanel parsed={resume.parsedData} /> : <p className="text-sm text-muted-foreground">No structured data was parsed from this file.</p>}
          </CardContent>
        </Card>
      </div>

      <Dialog
        open={confirmDelete}
        onClose={() => setConfirmDelete(false)}
        title="Delete this resume?"
        description="The file, extracted text and all analyses will be removed permanently."
        footer={
          <>
            <Button variant="outline" onClick={() => setConfirmDelete(false)}>Cancel</Button>
            <Button variant="destructive" loading={busy} onClick={() => void remove()}>Delete resume</Button>
          </>
        }
      />
    </div>
  )
}
