import * as React from 'react'
import { Link } from 'react-router-dom'
import { Area, AreaChart, CartesianGrid, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts'
import { Briefcase, CalendarClock, FileText, Sparkles, TrendingUp } from 'lucide-react'
import { api, errorMessage } from '@/lib/api'
import { formatDate, relativeTime } from '@/lib/utils'
import type { InterviewRow } from '@/lib/types'
import { useAuth } from '@/context/AuthContext'
import { Button } from '@/components/ui/button'
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card'
import { EmptyState } from '@/components/ui/feedback'
import { ListRow, MatchScoreBadge, PageHeader, PageSkeleton, ScoreRing, SkillChip, StatCard, StatusBadge } from '@/components/shared'

interface RecommendedJob {
  id: string
  title: string
  company: string
  location?: string | null
  remote?: boolean
  experienceLevel?: string
  matchScore: number
  matchedSkills: string[]
  missingSkills: string[]
}

interface DashboardData {
  resumeScore: number | null
  totalApplications: number
  statusDistribution: { status: string; label: string; count: number }[]
  skillGap: { skill: string; count: number }[]
  recommendedJobs: RecommendedJob[]
  applicationTrend: { date: string; count: number }[]
  recentActivity: { id?: string; title?: string; message?: string; createdAt?: string }[]
  unreadNotifications: number
  upcomingInterviews: InterviewRow[]
}

export default function CandidateDashboard() {
  const { user } = useAuth()
  const [data, setData] = React.useState<DashboardData | null>(null)
  const [loading, setLoading] = React.useState(true)
  const [error, setError] = React.useState<string | null>(null)

  const load = React.useCallback(() => {
    setLoading(true)
    setError(null)
    api.get<DashboardData>('/dashboard/candidate')
      .then(setData)
      .catch((err) => setError(errorMessage(err)))
      .finally(() => setLoading(false))
  }, [])

  React.useEffect(() => { load() }, [load])

  if (loading) return <PageSkeleton />
  if (error || !data) {
    return (
      <EmptyState
        icon={<TrendingUp className="h-4 w-4" />}
        title="Could not load your dashboard"
        description={error ?? 'Try again in a moment.'}
        action={<Button variant="outline" onClick={load}>Retry</Button>}
      />
    )
  }

  const firstName = user?.fullName?.split(' ')[0] ?? 'there'
  const trend = data.applicationTrend.map((d) => ({ ...d, label: d.date.slice(5) }))

  return (
    <div>
      <PageHeader
        title={`Welcome back, ${firstName}`}
        description="Your resume score, applications and recommended roles at a glance."
        actions={
          <>
            <Link to="/candidate/resumes"><Button variant="outline"><FileText /> Manage resumes</Button></Link>
            <Link to="/candidate/jobs"><Button><Briefcase /> Find jobs</Button></Link>
          </>
        }
      />

      <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
        <StatCard label="Primary resume score" value={data.resumeScore == null ? '—' : `${data.resumeScore}/100`} hint={data.resumeScore == null ? 'Analyze your primary resume' : 'Latest ATS compatibility score'} icon={<FileText className="h-4 w-4" />} />
        <StatCard label="Applications" value={data.totalApplications} hint="Submitted in total" icon={<Briefcase className="h-4 w-4" />} />
        <StatCard label="Upcoming interviews" value={data.upcomingInterviews.length} hint="Scheduled interviews" icon={<CalendarClock className="h-4 w-4" />} />
        <StatCard label="Unread notifications" value={data.unreadNotifications} hint="Updates since your last visit" icon={<Sparkles className="h-4 w-4" />} />
      </div>

      <div className="mt-6 grid gap-6 lg:grid-cols-3">
        <Card className="lg:col-span-3">
          <CardHeader><CardTitle>Recommended for you</CardTitle></CardHeader>
          <CardContent>
            {data.recommendedJobs.length === 0 ? (
              <EmptyState title="No recommendations yet" description="Upload a resume and add skills to your profile to get ranked job suggestions." action={<Link to="/candidate/profile"><Button size="sm" variant="outline">Add skills</Button></Link>} />
            ) : (
              <div className="grid gap-2 md:grid-cols-2">
                {data.recommendedJobs.slice(0, 6).map((j) => (
                  <ListRow
                    key={j.id}
                    to={`/candidate/jobs/${j.id}`}
                    title={j.title}
                    subtitle={`${j.company}${j.location ? ` · ${j.location}` : ''}${j.remote ? ' · Remote' : ''}`}
                    right={<MatchScoreBadge score={j.matchScore} />}
                  />
                ))}
              </div>
            )}
          </CardContent>
        </Card>

        <Card>
          <CardHeader><CardTitle>Resume score</CardTitle></CardHeader>
          <CardContent className="flex flex-col items-center gap-3">
            <ScoreRing score={data.resumeScore} />
            <Link to="/candidate/resumes" className="text-sm font-medium text-primary hover:underline">Open resumes →</Link>
          </CardContent>
        </Card>

        <Card>
          <CardHeader><CardTitle>Application status</CardTitle></CardHeader>
          <CardContent>
            {data.statusDistribution.length === 0 ? (
              <p className="text-sm text-muted-foreground">No applications yet. Your stage breakdown will appear here.</p>
            ) : (
              <ul className="space-y-2.5">
                {data.statusDistribution.map((s) => (
                  <li key={s.status} className="flex items-center justify-between gap-2 text-sm">
                    <StatusBadge status={s.status} />
                    <span className="font-semibold tabular-nums">{s.count}</span>
                  </li>
                ))}
              </ul>
            )}
          </CardContent>
        </Card>

        <Card>
          <CardHeader><CardTitle>Applications in the last 30 days</CardTitle></CardHeader>
          <CardContent className="h-52">
            <ResponsiveContainer width="100%" height="100%">
              <AreaChart data={trend} margin={{ top: 6, right: 6, left: -22, bottom: 0 }}>
                <defs>
                  <linearGradient id="trendFill" x1="0" y1="0" x2="0" y2="1">
                    <stop offset="0%" stopColor="hsl(var(--primary))" stopOpacity={0.35} />
                    <stop offset="100%" stopColor="hsl(var(--primary))" stopOpacity={0} />
                  </linearGradient>
                </defs>
                <CartesianGrid strokeDasharray="3 3" stroke="hsl(var(--border))" vertical={false} />
                <XAxis dataKey="label" tick={{ fontSize: 11, fill: 'hsl(var(--muted-foreground))' }} tickLine={false} axisLine={false} interval="preserveStartEnd" minTickGap={24} />
                <YAxis allowDecimals={false} tick={{ fontSize: 11, fill: 'hsl(var(--muted-foreground))' }} tickLine={false} axisLine={false} />
                <Tooltip contentStyle={{ background: 'hsl(var(--card))', border: '1px solid hsl(var(--border))', borderRadius: 8, fontSize: 12 }} labelStyle={{ color: 'hsl(var(--foreground))' }} formatter={(v) => [v, 'Applications']} />
                <Area type="monotone" dataKey="count" stroke="hsl(var(--primary))" strokeWidth={2} fill="url(#trendFill)" />
              </AreaChart>
            </ResponsiveContainer>
          </CardContent>
        </Card>

        <Card>
          <CardHeader><CardTitle>Skill gaps across your matches</CardTitle></CardHeader>
          <CardContent>
            {data.skillGap.length === 0 ? (
              <p className="text-sm text-muted-foreground">No missing skills found in your match results yet.</p>
            ) : (
              <div className="flex flex-wrap gap-1.5">
                {data.skillGap.map((g) => <SkillChip key={g.skill} name={`${g.skill} ×${g.count}`} tone="warning" />)}
              </div>
            )}
            <Link to="/candidate/interview-prep" className="mt-4 inline-flex text-sm font-medium text-primary hover:underline">Build a learning roadmap →</Link>
          </CardContent>
        </Card>

        <Card className="lg:col-span-3">
          <CardHeader><CardTitle>Upcoming interviews</CardTitle></CardHeader>
          <CardContent>
            {data.upcomingInterviews.length === 0 ? (
              <p className="text-sm text-muted-foreground">No scheduled interviews. When a recruiter schedules one, it appears here.</p>
            ) : (
              <div className="grid gap-2 md:grid-cols-2">
                {data.upcomingInterviews.map((i) => (
                  <Link key={i.id} to={`/candidate/applications/${i.applicationId}`} className="flex items-center justify-between gap-3 rounded-lg border p-3 hover:bg-secondary/30">
                    <div className="min-w-0">
                      <p className="truncate text-sm font-medium">{i.jobTitle}</p>
                      <p className="text-xs text-muted-foreground">{formatDate(i.scheduledAt, true)} · {i.durationMinutes} min · {i.mode}</p>
                    </div>
                    <StatusBadge status={i.status} />
                  </Link>
                ))}
              </div>
            )}
          </CardContent>
        </Card>

        <Card className="lg:col-span-3">
          <CardHeader><CardTitle>Recent activity</CardTitle></CardHeader>
          <CardContent>
            {data.recentActivity.length === 0 ? (
              <p className="text-sm text-muted-foreground">No recent activity.</p>
            ) : (
              <ul className="divide-y">
                {data.recentActivity.map((a, idx) => (
                  <li key={a.id ?? idx} className="flex items-start justify-between gap-3 py-2.5 first:pt-0 last:pb-0">
                    <div className="min-w-0">
                      <p className="text-sm font-medium">{a.title ?? 'Notification'}</p>
                      <p className="text-xs text-muted-foreground">{a.message}</p>
                    </div>
                    <span className="shrink-0 text-[11px] text-muted-foreground">{relativeTime(a.createdAt)}</span>
                  </li>
                ))}
              </ul>
            )}
          </CardContent>
        </Card>
      </div>
    </div>
  )
}
