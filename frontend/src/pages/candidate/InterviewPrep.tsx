import * as React from 'react'
import { BookOpen, GraduationCap, Loader2, RefreshCw, Sparkles } from 'lucide-react'
import { api, errorMessage, type PageResult } from '@/lib/api'
import { formatDate, relativeTime } from '@/lib/utils'
import type { JobSummary, Question } from '@/lib/types'
import { Button } from '@/components/ui/button'
import { Badge } from '@/components/ui/badge'
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card'
import { EmptyState } from '@/components/ui/feedback'
import { Field, Select, Textarea } from '@/components/ui/form'
import { useToast } from '@/components/ui/toast'
import { PageHeader, SkillChip } from '@/components/shared'

interface SkillGap {
  jobId: string
  jobTitle: string
  matchedSkills: { name: string; required?: boolean; weight?: number }[]
  missingSkills: ({ name: string; required?: boolean; weight?: number } | string)[]
  learningPath: { skill: string; priority: string; topics: string[]; resource_hint?: string }[]
  roadmap: { phase: number; weeks?: string; focus: string; topics?: string[]; outcome?: string }[]
  projects: { title: string; description?: string; skills?: string[] }[]
  engine: string
}

interface Session {
  id: string
  jobId?: string | null
  jobTitle?: string | null
  questionCount: number
  provider: string
  selfRating?: number | null
  notes?: string | null
  createdAt: string
}

interface Generated {
  sessionId: string
  jobTitle: string
  provider: string
  questions: Question[]
  createdAt: string
}

type Tab = 'questions' | 'gap' | 'history'

const CATEGORIES = ['ALL', 'TECHNICAL', 'DSA', 'PROJECT', 'BEHAVIORAL']

export default function InterviewPrep() {
  const toast = useToast()
  const [jobs, setJobs] = React.useState<JobSummary[]>([])
  const [jobId, setJobId] = React.useState('')
  const [tab, setTab] = React.useState<Tab>('questions')

  const [generating, setGenerating] = React.useState(false)
  const [generated, setGenerated] = React.useState<Generated | null>(null)
  const [genError, setGenError] = React.useState<string | null>(null)
  const [category, setCategory] = React.useState('ALL')
  const [pastQuestions, setPastQuestions] = React.useState<Question[]>([])
  const [showPast, setShowPast] = React.useState(false)

  const [gap, setGap] = React.useState<SkillGap | null>(null)
  const [gapLoading, setGapLoading] = React.useState(false)
  const [gapError, setGapError] = React.useState<string | null>(null)

  const [sessions, setSessions] = React.useState<Session[]>([])
  const [historyLoading, setHistoryLoading] = React.useState(true)
  const [ratings, setRatings] = React.useState<Record<string, { rating: string; notes: string }>>({})
  const [savingId, setSavingId] = React.useState<string | null>(null)

  React.useEffect(() => {
    api.get<PageResult<JobSummary>>('/jobs?size=50&sort=newest', { auth: false })
      .then((res) => {
        setJobs(res.content)
        if (res.content.length > 0) setJobId((cur) => cur || res.content[0].id)
      })
      .catch(() => undefined)
  }, [])

  const loadHistory = React.useCallback(async () => {
    setHistoryLoading(true)
    try {
      setSessions(await api.get<Session[]>('/interview-prep/history'))
    } catch {
      setSessions([])
    } finally {
      setHistoryLoading(false)
    }
  }, [])

  React.useEffect(() => { void loadHistory() }, [loadHistory])

  async function generate() {
    if (!jobId) return
    setGenerating(true)
    setGenError(null)
    try {
      const res = await api.post<Generated>('/interview-prep/generate', { jobId })
      setGenerated(res)
      setCategory('ALL')
      toast.success('Questions generated', `${res.questions.length} questions ready`)
      void loadHistory()
    } catch (err) {
      setGenError(errorMessage(err))
    } finally {
      setGenerating(false)
    }
  }

  async function analyzeGap() {
    if (!jobId) return
    setGapLoading(true)
    setGapError(null)
    try {
      setGap(await api.get<SkillGap>(`/interview-prep/skill-gap?jobId=${encodeURIComponent(jobId)}`))
    } catch (err) {
      setGapError(errorMessage(err))
    } finally {
      setGapLoading(false)
    }
  }

  async function loadPast() {
    if (pastQuestions.length > 0) { setShowPast((v) => !v); return }
    setShowPast(true)
    try {
      setPastQuestions(await api.get<Question[]>('/interview-prep/questions'))
    } catch (err) {
      toast.error('Could not load past questions', errorMessage(err))
    }
  }

  async function saveFeedback(s: Session) {
    const entry = ratings[s.id] ?? { rating: s.selfRating ? String(s.selfRating) : '', notes: s.notes ?? '' }
    setSavingId(s.id)
    try {
      await api.patch(`/interview-prep/sessions/${s.id}`, {
        selfRating: entry.rating ? Number(entry.rating) : null,
        notes: entry.notes,
      })
      toast.success('Practice feedback saved')
      await loadHistory()
    } catch (err) {
      toast.error('Could not save feedback', errorMessage(err))
    } finally {
      setSavingId(null)
    }
  }

  const filtered = generated?.questions.filter((q) => category === 'ALL' || q.category === category) ?? []

  return (
    <div>
      <PageHeader
        title="Interview preparation"
        description="Generate role-specific practice questions from this job and your resume, and find the skills to learn next."
      />

      <div className="surface mb-6 flex flex-col gap-3 p-4 sm:flex-row sm:items-end">
        <Field label="Target job" htmlFor="prep-job" className="flex-1">
          <Select id="prep-job" value={jobId} onChange={(e) => setJobId(e.target.value)}>
            <option value="">Select a job</option>
            {jobs.map((j) => <option key={j.id} value={j.id}>{j.title} — {j.company}</option>)}
          </Select>
        </Field>
        <div className="flex flex-wrap gap-2">
          <Button onClick={() => void generate()} loading={generating} disabled={!jobId}><Sparkles /> Generate questions</Button>
          <Button variant="outline" onClick={() => { setTab('gap'); void analyzeGap() }} loading={gapLoading} disabled={!jobId}><BookOpen /> Skill gap</Button>
        </div>
      </div>

      <div className="mb-6 flex gap-1 rounded-lg border bg-card p-1" role="tablist" aria-label="Interview preparation sections">
        {([
          ['questions', 'Practice questions'],
          ['gap', 'Skill gap & roadmap'],
          ['history', 'Practice history'],
        ] as [Tab, string][]).map(([key, label]) => (
          <button
            key={key}
            role="tab"
            aria-selected={tab === key}
            onClick={() => setTab(key)}
            className={`flex-1 rounded-md px-3 py-1.5 text-sm font-medium transition-colors ${tab === key ? 'bg-primary/15 text-primary' : 'text-muted-foreground hover:bg-secondary/60'}`}
          >
            {label}
          </button>
        ))}
      </div>

      {tab === 'questions' && (
        <div className="space-y-4">
          {genError && <p className="rounded-md border border-destructive/30 bg-destructive/10 px-3 py-2 text-sm text-destructive" role="alert">{genError}</p>}
          {generating && (
            <div className="flex items-center justify-center gap-2 rounded-lg border border-dashed p-10 text-sm text-muted-foreground">
              <Loader2 className="h-4 w-4 animate-spin" /> Building questions for this role…
            </div>
          )}
          {!generating && !generated && (
            <EmptyState
              icon={<GraduationCap className="h-4 w-4" />}
              title="No question set yet"
              description="Choose a job above and generate technical, DSA, project and behavioral questions. Suggested answers and tips are included."
              action={<Button onClick={() => void generate()} disabled={!jobId}><Sparkles /> Generate questions</Button>}
            />
          )}
          {!generating && generated && (
            <>
              <div className="flex flex-col gap-2 sm:flex-row sm:items-center sm:justify-between">
                <div>
                  <p className="text-sm font-medium">{generated.jobTitle}</p>
                  <p className="text-xs text-muted-foreground">
                    {generated.questions.length} questions · engine: {generated.provider} · {formatDate(generated.createdAt, true)}
                  </p>
                </div>
                <Button variant="outline" size="sm" onClick={() => void generate()} loading={generating}><RefreshCw /> Regenerate</Button>
              </div>
              <div className="flex flex-wrap gap-1.5">
                {CATEGORIES.map((c) => (
                  <button
                    key={c}
                    onClick={() => setCategory(c)}
                    className={`rounded-full border px-3 py-1 text-xs font-medium transition-colors ${category === c ? 'border-primary bg-primary/15 text-primary' : 'text-muted-foreground hover:bg-secondary/60'}`}
                  >
                    {c === 'ALL' ? `All (${generated.questions.length})` : `${c} (${generated.questions.filter((q) => q.category === c).length})`}
                  </button>
                ))}
              </div>
              <div className="space-y-3">
                {filtered.map((q, i) => (
                  <details key={q.id ?? i} className="surface group p-4">
                    <summary className="cursor-pointer list-none">
                      <div className="flex items-start justify-between gap-3">
                        <div className="min-w-0">
                          <div className="mb-1.5 flex flex-wrap items-center gap-1.5">
                            <Badge variant="accent">{q.category}</Badge>
                            <Badge variant={q.difficulty === 'HIGH' ? 'destructive' : q.difficulty === 'EASY' ? 'success' : 'warning'}>{q.difficulty}</Badge>
                          </div>
                          <p className="text-sm font-medium">{q.question}</p>
                        </div>
                        <span className="shrink-0 text-xs text-primary group-open:hidden">Show answer</span>
                        <span className="hidden shrink-0 text-xs text-muted-foreground group-open:inline">Hide</span>
                      </div>
                    </summary>
                    <div className="mt-4 space-y-3 border-t pt-4 text-sm">
                      <div>
                        <p className="mb-1 text-xs font-medium uppercase tracking-wide text-muted-foreground">Suggested answer</p>
                        <p className="whitespace-pre-line leading-relaxed">{q.suggestedAnswer}</p>
                      </div>
                      {q.explanation && (
                        <div className="rounded-md border bg-secondary/30 p-3 text-xs text-muted-foreground">
                          <span className="font-medium text-foreground">Tip: </span>{q.explanation}
                        </div>
                      )}
                    </div>
                  </details>
                ))}
              </div>
            </>
          )}

          <div className="pt-2">
            <Button variant="ghost" size="sm" onClick={() => void loadPast()}>{showPast ? 'Hide' : 'Show'} all past questions</Button>
            {showPast && (
              pastQuestions.length === 0 ? <p className="mt-2 text-sm text-muted-foreground">No past questions yet.</p> : (
                <div className="mt-3 space-y-2">
                  {pastQuestions.slice(0, 30).map((q) => (
                    <details key={q.id} className="rounded-lg border p-3 text-sm">
                      <summary className="cursor-pointer">
                        <Badge variant="muted" className="mr-2">{q.category}</Badge>
                        {q.question}
                      </summary>
                      <p className="mt-2 whitespace-pre-line text-xs text-muted-foreground">{q.suggestedAnswer}</p>
                    </details>
                  ))}
                </div>
              )
            )}
          </div>
        </div>
      )}

      {tab === 'gap' && (
        <div className="space-y-4">
          {gapError && <p className="rounded-md border border-destructive/30 bg-destructive/10 px-3 py-2 text-sm text-destructive" role="alert">{gapError}</p>}
          {!gap && !gapLoading && (
            <EmptyState
              icon={<BookOpen className="h-4 w-4" />}
              title="Compare your skills with a job"
              description="Pick a job above and analyze the gap. You will get missing skills, a learning path, a phased roadmap and project ideas."
              action={<Button onClick={() => void analyzeGap()} disabled={!jobId}>Analyze skill gap</Button>}
            />
          )}
          {gapLoading && <div className="flex items-center justify-center gap-2 rounded-lg border border-dashed p-10 text-sm text-muted-foreground"><Loader2 className="h-4 w-4 animate-spin" /> Analyzing skill gap…</div>}
          {gap && !gapLoading && (
            <>
              <Card>
                <CardHeader><CardTitle>{gap.jobTitle} · skill comparison</CardTitle></CardHeader>
                <CardContent className="space-y-4">
                  <div>
                    <p className="mb-1.5 text-xs font-medium uppercase tracking-wide text-muted-foreground">Skills you have</p>
                    {gap.matchedSkills.length === 0 ? <p className="text-sm text-muted-foreground">None of the job skills are on your profile yet.</p> : (
                      <div className="flex flex-wrap gap-1.5">{gap.matchedSkills.map((s) => <SkillChip key={s.name} name={s.name} tone="success" />)}</div>
                    )}
                  </div>
                  <div>
                    <p className="mb-1.5 text-xs font-medium uppercase tracking-wide text-muted-foreground">Skills to build</p>
                    {gap.missingSkills.length === 0 ? <p className="text-sm text-muted-foreground">You cover all listed job skills. Focus on depth and interview stories.</p> : (
                      <div className="flex flex-wrap gap-1.5">
                        {gap.missingSkills.map((s) => {
                          const name = typeof s === 'string' ? s : s.name
                          const req = typeof s === 'string' ? false : s.required
                          return <SkillChip key={name} name={`${name}${req ? ' *' : ''}`} tone="warning" title={req ? 'Required' : 'Preferred'} />
                        })}
                      </div>
                    )}
                  </div>
                  <p className="text-xs text-muted-foreground">Engine: {gap.engine}. Add skills on your <a className="text-primary hover:underline" href="/candidate/profile">profile</a> to update this comparison.</p>
                </CardContent>
              </Card>

              {gap.learningPath?.length > 0 && (
                <Card>
                  <CardHeader><CardTitle>Learning path</CardTitle></CardHeader>
                  <CardContent className="space-y-3">
                    {gap.learningPath.map((lp) => (
                      <div key={lp.skill} className="rounded-lg border p-4">
                        <div className="flex flex-wrap items-center justify-between gap-2">
                          <p className="text-sm font-semibold">{lp.skill}</p>
                          <Badge variant={lp.priority === 'HIGH' ? 'destructive' : 'warning'}>{lp.priority} priority</Badge>
                        </div>
                        {!!lp.topics?.length && (
                          <ul className="mt-2 list-disc space-y-0.5 pl-4 text-xs text-muted-foreground">
                            {lp.topics.map((t, i) => <li key={i}>{t}</li>)}
                          </ul>
                        )}
                        {lp.resource_hint && <p className="mt-2 text-xs text-muted-foreground"><span className="font-medium text-foreground">Where to start: </span>{lp.resource_hint}</p>}
                      </div>
                    ))}
                  </CardContent>
                </Card>
              )}

              {gap.roadmap?.length > 0 && (
                <Card>
                  <CardHeader><CardTitle>Phased roadmap</CardTitle></CardHeader>
                  <CardContent>
                    <ol className="relative space-y-4 border-l pl-5">
                      {gap.roadmap.map((r) => (
                        <li key={r.phase} className="relative">
                          <span className="absolute -left-[1.6rem] top-1 flex h-4 w-4 items-center justify-center rounded-full bg-primary text-[9px] font-bold text-primary-foreground">{r.phase}</span>
                          <div className="flex flex-wrap items-center gap-2">
                            <p className="text-sm font-medium">{r.focus}</p>
                            {r.weeks && <span className="text-xs text-muted-foreground">· {r.weeks} {r.weeks.includes('-') || /\d/.test(r.weeks) ? 'weeks' : ''}</span>}
                          </div>
                          {!!r.topics?.length && (
                            <ul className="mt-1 list-disc space-y-0.5 pl-4 text-xs text-muted-foreground">{r.topics.map((t, i) => <li key={i}>{t}</li>)}</ul>
                          )}
                          {r.outcome && <p className="mt-1 text-xs text-muted-foreground"><span className="font-medium text-foreground">Outcome: </span>{r.outcome}</p>}
                        </li>
                      ))}
                    </ol>
                  </CardContent>
                </Card>
              )}

              {gap.projects?.length > 0 && (
                <Card>
                  <CardHeader><CardTitle>Project ideas</CardTitle></CardHeader>
                  <CardContent className="space-y-3">
                    {gap.projects.map((p, i) => (
                      <div key={i} className="rounded-lg border p-4">
                        <p className="text-sm font-medium">{p.title}</p>
                        {p.description && <p className="mt-1 text-sm text-muted-foreground">{p.description}</p>}
                        {!!p.skills?.length && <div className="mt-2 flex flex-wrap gap-1.5">{p.skills.map((s) => <SkillChip key={s} name={s} tone="muted" />)}</div>}
                      </div>
                    ))}
                  </CardContent>
                </Card>
              )}
            </>
          )}
        </div>
      )}

      {tab === 'history' && (
        <div className="space-y-3">
          {historyLoading ? (
            <p className="text-sm text-muted-foreground">Loading practice history…</p>
          ) : sessions.length === 0 ? (
            <EmptyState icon={<GraduationCap className="h-4 w-4" />} title="No practice sessions yet" description="Generate a question set and rate your confidence to track progress." />
          ) : (
            sessions.map((s) => {
              const entry = ratings[s.id] ?? { rating: s.selfRating ? String(s.selfRating) : '', notes: s.notes ?? '' }
              return (
                <div key={s.id} className="surface space-y-3 p-4">
                  <div className="flex flex-wrap items-center justify-between gap-2">
                    <div>
                      <p className="text-sm font-medium">{s.jobTitle ?? 'General practice'}</p>
                      <p className="text-xs text-muted-foreground">{s.questionCount} questions · engine: {s.provider} · {relativeTime(s.createdAt)}</p>
                    </div>
                    {s.selfRating ? <Badge variant="success">Self-rated {s.selfRating}/5</Badge> : <Badge variant="muted">Not rated</Badge>}
                  </div>
                  <div className="grid gap-3 sm:grid-cols-[140px_1fr_auto] sm:items-end">
                    <Field label="Confidence" htmlFor={`rating-${s.id}`}>
                      <Select
                        id={`rating-${s.id}`}
                        value={entry.rating}
                        onChange={(e) => setRatings((r) => ({ ...r, [s.id]: { ...entry, rating: e.target.value } }))}
                      >
                        <option value="">Not rated</option>
                        {[1, 2, 3, 4, 5].map((n) => <option key={n} value={n}>{n} / 5</option>)}
                      </Select>
                    </Field>
                    <Field label="Practice notes" htmlFor={`notes-${s.id}`}>
                      <Textarea
                        id={`notes-${s.id}`}
                        className="min-h-[38px]"
                        maxLength={2000}
                        value={entry.notes}
                        onChange={(e) => setRatings((r) => ({ ...r, [s.id]: { ...entry, notes: e.target.value } }))}
                        placeholder="What went well? What needs more practice?"
                      />
                    </Field>
                    <Button variant="outline" loading={savingId === s.id} onClick={() => void saveFeedback(s)}>Save</Button>
                  </div>
                </div>
              )
            })
          )}
        </div>
      )}
    </div>
  )
}
