import * as React from 'react'
import { Activity, Cpu, Database, HardDrive, RefreshCw } from 'lucide-react'
import { api, errorMessage } from '@/lib/api'
import { Button } from '@/components/ui/button'
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card'
import { EmptyState, Progress, Skeleton } from '@/components/ui/feedback'
import { useToast } from '@/components/ui/toast'
import { PageHeader, StatCard, StatusBadge } from '@/components/shared'

interface Health {
  status: string
  aiService: string
  database: string
  counts: { users: number; jobs: number; applications: number; resumes: number }
  runtime: { uptimeSeconds: number; heapUsedMb: number; heapMaxMb: number }
}

function formatUptime(seconds: number) {
  const d = Math.floor(seconds / 86400)
  const h = Math.floor((seconds % 86400) / 3600)
  const m = Math.floor((seconds % 3600) / 60)
  if (d > 0) return `${d}d ${h}h ${m}m`
  if (h > 0) return `${h}h ${m}m`
  return `${m}m ${seconds % 60}s`
}

export default function AdminOverview() {
  const toast = useToast()
  const [health, setHealth] = React.useState<Health | null>(null)
  const [loading, setLoading] = React.useState(true)
  const [error, setError] = React.useState<string | null>(null)
  const [refreshing, setRefreshing] = React.useState(false)

  const load = React.useCallback(async (manual = false) => {
    if (manual) setRefreshing(true)
    else setLoading(true)
    try {
      setHealth(await api.get<Health>('/admin/health'))
      setError(null)
      if (manual) toast.success('Health refreshed')
    } catch (err) {
      setError(errorMessage(err))
    } finally {
      setLoading(false)
      setRefreshing(false)
    }
  }, [toast])

  React.useEffect(() => {
    void load()
    const t = window.setInterval(() => void load(), 30_000)
    return () => window.clearInterval(t)
  }, [load])

  if (loading) return <div className="space-y-4"><Skeleton className="h-8 w-48" /><Skeleton className="h-28" /><Skeleton className="h-64" /></div>
  if (error || !health) {
    return <EmptyState icon={<Activity className="h-4 w-4" />} title="Could not load system health" description={error ?? 'Try again.'} action={<Button variant="outline" onClick={() => void load()}>Retry</Button>} />
  }

  const heapPct = health.runtime.heapMaxMb > 0 ? Math.round((health.runtime.heapUsedMb / health.runtime.heapMaxMb) * 100) : 0

  return (
    <div>
      <PageHeader
        title="System overview"
        description="Real-time service status and platform counts. Refreshes every 30 seconds."
        actions={<Button variant="outline" size="sm" loading={refreshing} onClick={() => void load(true)}><RefreshCw /> Refresh</Button>}
      />

      <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
        <StatCard label="Users" value={health.counts.users} hint="Registered accounts" icon={<Activity className="h-4 w-4" />} />
        <StatCard label="Jobs" value={health.counts.jobs} hint="All job postings" icon={<Database className="h-4 w-4" />} />
        <StatCard label="Applications" value={health.counts.applications} hint="Submitted applications" icon={<HardDrive className="h-4 w-4" />} />
        <StatCard label="Resumes" value={health.counts.resumes} hint="Stored resume files" icon={<Cpu className="h-4 w-4" />} />
      </div>

      <div className="mt-6 grid gap-6 lg:grid-cols-2">
        <Card>
          <CardHeader><CardTitle>Service status</CardTitle></CardHeader>
          <CardContent className="space-y-3">
            <div className="flex items-center justify-between rounded-lg border p-3">
              <span className="text-sm">API backend</span>
              <StatusBadge status={health.status} />
            </div>
            <div className="flex items-center justify-between rounded-lg border p-3">
              <span className="text-sm">PostgreSQL database</span>
              <StatusBadge status={health.database} />
            </div>
            <div className="flex items-center justify-between rounded-lg border p-3">
              <div>
                <span className="text-sm">AI service</span>
                <p className="text-xs text-muted-foreground">When down, built-in fallback matching, analysis and templates keep working.</p>
              </div>
              <StatusBadge status={health.aiService} />
            </div>
          </CardContent>
        </Card>

        <Card>
          <CardHeader><CardTitle>Runtime</CardTitle></CardHeader>
          <CardContent className="space-y-4">
            <div className="flex items-center justify-between text-sm">
              <span className="text-muted-foreground">Uptime</span>
              <span className="font-medium tabular-nums">{formatUptime(health.runtime.uptimeSeconds)}</span>
            </div>
            <div>
              <div className="mb-1.5 flex items-center justify-between text-sm">
                <span className="text-muted-foreground">JVM heap</span>
                <span className="font-medium tabular-nums">{health.runtime.heapUsedMb} / {health.runtime.heapMaxMb} MB</span>
              </div>
              <Progress value={health.runtime.heapUsedMb} max={Math.max(1, health.runtime.heapMaxMb)} tone={heapPct >= 85 ? 'destructive' : heapPct >= 65 ? 'warning' : 'primary'} />
            </div>
            <p className="text-xs text-muted-foreground">Values come from the running backend. No sample or placeholder numbers are shown.</p>
          </CardContent>
        </Card>
      </div>
    </div>
  )
}
