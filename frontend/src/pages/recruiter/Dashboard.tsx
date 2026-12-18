import * as React from 'react'
import { Link } from 'react-router-dom'
import { Area, AreaChart, Bar, BarChart, CartesianGrid, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts'
import { Activity, Briefcase, CalendarClock, ClipboardList } from 'lucide-react'
import { api, errorMessage } from '@/lib/api'
import { formatDate, relativeTime } from '@/lib/utils'
import type { InterviewRow } from '@/lib/types'
import { useAuth } from '@/context/AuthContext'
import { Button } from '@/components/ui/button'
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card'
import { EmptyState } from '@/components/ui/feedback'
import { ListRow, MatchScoreBadge, PageHeader, PageSkeleton, StatCard, StatusBadge } from '@/components/shared'

interface DashboardData {
  activeJobs: number
  totalJobs: number
  totalApplications: number
  funnel: { status: string; label: string; count: number }[]
  applicationTrend: { date: string; count: number }[]
  skillDistribution: { skill: string; jobs: number }[]
  upcomingInterviews: InterviewRow[]
  recentActivity: { applicationId: string; candidateName: string; jobTitle: string; status: string; matchScore: number | null; createdAt: string }[]
}

export default function RecruiterDashboard() {
  const { user } = useAuth()
  const [data, setData] = React.useState<DashboardData | null>(null)
  const [loading, setLoading] = React.useState(true)
  const [error, setError] = React.useState<string | null>(null)

  const load = React.useCallback(() => {
    setLoading(true)
    setError(null)
    api.get<DashboardData>('/dashboard/recruiter')
      .then(setData)
      .catch((err) => setError(errorMessage(err)))
      .finally(() => setLoading(false))
  }, [])

  React.useEffect(() => { load() }, [load])

  if (loading) return <PageSkeleton />
  if (error || !data) {
    return <EmptyState icon={<Activity className="h-4 w-4" />} title="Could not load your dashboard" description={error ?? 'Try again in a moment.'} action={<Button variant="outline" onClick={load}>Retry</Button>} />
  }

  const firstName = user?.fullName?.split(' ')[0] ?? 'there'
  const trend = data.applicationTrend.map((d) => ({ ...d, label: d.date.slice(5) }))

  return (
    <div>
      <PageHeader
        title={`Welcome back, ${firstName}`}
        description="Your jobs, applicant pipeline and upcoming interviews."
        actions={
          <>
            <Link to="/recruiter/jobs"><Button variant="outline"><Briefcase /> My jobs</Button></Link>
            <Link to="/recruiter/jobs/new"><Button>Post a job</Button></Link>
          </>
        }
      />

      <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
        <StatCard label="Active jobs" value={data.activeJobs} hint={`${data.totalJobs} jobs in total`} icon={<Briefcase className="h-4 w-4" />} />
        <StatCard label="Total applications" value={data.totalApplications} hint="Across all your jobs" icon={<ClipboardList className="h-4 w-4" />} />
        <StatCard label="Upcoming interviews" value={data.upcomingInterviews.length} hint="Scheduled interviews" icon={<CalendarClock className="h-4 w-4" />} />
        <StatCard label="In review" value={data.funnel.find((f) => f.status === 'UNDER_REVIEW')?.count ?? 0} hint="Applications waiting for a decision" icon={<Activity className="h-4 w-4" />} />
      </div>

      <div className="mt-6 grid gap-6 lg:grid-cols-2">
        <Card>
          <CardHeader><CardTitle>Hiring pipeline by stage</CardTitle></CardHeader>
          <CardContent className="h-64">
            <ResponsiveContainer width="100%" height="100%">
              <BarChart data={data.funnel} margin={{ top: 6, right: 6, left: -22, bottom: 0 }}>
                <CartesianGrid strokeDasharray="3 3" stroke="hsl(var(--border))" vertical={false} />
                <XAxis dataKey="status" tick={{ fontSize: 9, fill: 'hsl(var(--muted-foreground))' }} tickLine={false} axisLine={false} interval={0} angle={-25} textAnchor="end" height={54} />
                <YAxis allowDecimals={false} tick={{ fontSize: 11, fill: 'hsl(var(--muted-foreground))' }} tickLine={false} axisLine={false} />
                <Tooltip contentStyle={{ background: 'hsl(var(--card))', border: '1px solid hsl(var(--border))', borderRadius: 8, fontSize: 12 }} formatter={(v) => [v, 'Applications']} />
                <Bar dataKey="count" fill="hsl(var(--primary))" radius={[4, 4, 0, 0]} maxBarSize={44} />
              </BarChart>
            </ResponsiveContainer>
          </CardContent>
        </Card>

        <Card>
          <CardHeader><CardTitle>Applications in the last 30 days</CardTitle></CardHeader>
          <CardContent className="h-64">
            <ResponsiveContainer width="100%" height="100%">
              <AreaChart data={trend} margin={{ top: 6, right: 6, left: -22, bottom: 0 }}>
                <defs>
                  <linearGradient id="recTrendFill" x1="0" y1="0" x2="0" y2="1">
                    <stop offset="0%" stopColor="hsl(var(--primary))" stopOpacity={0.35} />
                    <stop offset="100%" stopColor="hsl(var(--primary))" stopOpacity={0} />
                  </linearGradient>
                </defs>
                <CartesianGrid strokeDasharray="3 3" stroke="hsl(var(--border))" vertical={false} />
                <XAxis dataKey="label" tick={{ fontSize: 11, fill: 'hsl(var(--muted-foreground))' }} tickLine={false} axisLine={false} interval="preserveStartEnd" minTickGap={24} />
                <YAxis allowDecimals={false} tick={{ fontSize: 11, fill: 'hsl(var(--muted-foreground))' }} tickLine={false} axisLine={false} />
                <Tooltip contentStyle={{ background: 'hsl(var(--card))', border: '1px solid hsl(var(--border))', borderRadius: 8, fontSize: 12 }} formatter={(v) => [v, 'Applications']} />
                <Area type="monotone" dataKey="count" stroke="hsl(var(--primary))" strokeWidth={2} fill="url(#recTrendFill)" />
              </AreaChart>
            </ResponsiveContainer>
          </CardContent>
        </Card>

        <Card>
          <CardHeader><CardTitle>Most requested skills in your jobs</CardTitle></CardHeader>
          <CardContent>
            {data.skillDistribution.length === 0 ? (
              <p className="text-sm text-muted-foreground">Publish a job with skills to see them here.</p>
            ) : (
              <ul className="space-y-2">
                {data.skillDistribution.map((s) => (
                  <li key={s.skill} className="flex items-center justify-between gap-3 text-sm">
                    <span>{s.skill}</span>
                    <span className="text-xs text-muted-foreground">{s.jobs} {s.jobs === 1 ? 'job' : 'jobs'}</span>
                  </li>
                ))}
              </ul>
            )}
          </CardContent>
        </Card>

        <Card>
          <CardHeader><CardTitle>Upcoming interviews</CardTitle></CardHeader>
          <CardContent>
            {data.upcomingInterviews.length === 0 ? (
              <p className="text-sm text-muted-foreground">No scheduled interviews. Shortlist an applicant to schedule one.</p>
            ) : (
              <div className="space-y-2">
                {data.upcomingInterviews.map((i) => (
                  <Link key={i.id} to={`/recruiter/applications/${i.applicationId}`} className="flex items-center justify-between gap-3 rounded-lg border p-3 hover:bg-secondary/30">
                    <div className="min-w-0">
                      <p className="truncate text-sm font-medium">{i.candidateName} · {i.jobTitle}</p>
                      <p className="text-xs text-muted-foreground">{formatDate(i.scheduledAt, true)} · {i.durationMinutes} min · {i.mode}</p>
                    </div>
                    <StatusBadge status={i.status} />
                  </Link>
                ))}
              </div>
            )}
          </CardContent>
        </Card>

        <Card className="lg:col-span-2">
          <CardHeader><CardTitle>Recent applicants</CardTitle></CardHeader>
          <CardContent>
            {data.recentActivity.length === 0 ? (
              <p className="text-sm text-muted-foreground">No applications yet. Publish a job to start receiving applicants.</p>
            ) : (
              <div className="grid gap-2 md:grid-cols-2">
                {data.recentActivity.map((a) => (
                  <ListRow
                    key={a.applicationId}
                    to={`/recruiter/applications/${a.applicationId}`}
                    title={a.candidateName}
                    subtitle={`${a.jobTitle} · ${relativeTime(a.createdAt)}`}
                    right={<span className="flex shrink-0 items-center gap-1.5"><MatchScoreBadge score={a.matchScore} showLabel={false} /><StatusBadge status={a.status} /></span>}
                  />
                ))}
              </div>
            )}
          </CardContent>
        </Card>
      </div>
    </div>
  )
}
