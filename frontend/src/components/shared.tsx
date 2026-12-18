import * as React from 'react'
import { Link } from 'react-router-dom'
import { ArrowLeft, CheckCircle2, ChevronRight, ShieldAlert } from 'lucide-react'
import { Badge } from '@/components/ui/badge'
import { Skeleton } from '@/components/ui/feedback'
import { cn, humanize, scoreTone } from '@/lib/utils'
import type { MatchResult } from '@/lib/types'

export function PageHeader({ title, description, actions }: {
  title: string
  description?: string
  actions?: React.ReactNode
}) {
  return (
    <div className="mb-6 flex flex-col gap-3 sm:flex-row sm:items-end sm:justify-between">
      <div className="space-y-1">
        <h1 className="page-title">{title}</h1>
        {description && <p className="page-subtitle max-w-2xl">{description}</p>}
      </div>
      {actions && <div className="flex flex-wrap items-center gap-2">{actions}</div>}
    </div>
  )
}

export function BackLink({ to, children }: { to: string; children: React.ReactNode }) {
  return (
    <Link to={to} className="mb-4 inline-flex items-center gap-1.5 text-sm text-muted-foreground transition-colors hover:text-foreground">
      <ArrowLeft className="h-3.5 w-3.5" />
      {children}
    </Link>
  )
}

const STATUS_TONES: Record<string, 'default' | 'secondary' | 'accent' | 'outline' | 'success' | 'warning' | 'destructive' | 'muted'> = {
  APPLIED: 'muted',
  UNDER_REVIEW: 'warning',
  SHORTLISTED: 'default',
  INTERVIEW_SCHEDULED: 'accent',
  INTERVIEW_COMPLETED: 'accent',
  OFFERED: 'success',
  REJECTED: 'destructive',
  WITHDRAWN: 'outline',
  PUBLISHED: 'success',
  DRAFT: 'muted',
  CLOSED: 'secondary',
  SCHEDULED: 'accent',
  COMPLETED: 'success',
  CANCELLED: 'destructive',
  OPEN: 'warning',
  DISMISSED: 'muted',
  ACTIONED: 'success',
  UP: 'success',
  DOWN: 'destructive',
}

export function StatusBadge({ status, className }: { status?: string | null; className?: string }) {
  if (!status) return null
  return (
    <Badge variant={STATUS_TONES[status] ?? 'secondary'} className={className}>
      {humanize(status)}
    </Badge>
  )
}

export function ScoreRing({ score, size = 96, label = 'ATS score' }: { score?: number | null; size?: number; label?: string }) {
  const value = score == null ? null : Math.max(0, Math.min(100, Math.round(score)))
  const radius = (size - 10) / 2
  const circ = 2 * Math.PI * radius
  const dash = value == null ? 0 : (value / 100) * circ
  const stroke = value == null ? 'hsl(var(--muted-foreground))'
    : value >= 75 ? 'hsl(var(--success))'
    : value >= 50 ? 'hsl(var(--warning))'
    : 'hsl(var(--destructive))'
  return (
    <div className="flex flex-col items-center gap-1" role="img" aria-label={value == null ? `${label}: not available` : `${label}: ${value} out of 100`}>
      <div className="relative" style={{ width: size, height: size }}>
        <svg width={size} height={size} className="-rotate-90">
          <circle cx={size / 2} cy={size / 2} r={radius} fill="none" stroke="hsl(var(--muted))" strokeWidth={7} />
          <circle
            cx={size / 2} cy={size / 2} r={radius} fill="none" stroke={stroke} strokeWidth={7}
            strokeLinecap="round" strokeDasharray={`${dash} ${circ}`}
            className="transition-all duration-700"
          />
        </svg>
        <span className="absolute inset-0 flex items-center justify-center text-xl font-semibold tabular-nums">
          {value == null ? '—' : value}
        </span>
      </div>
      <span className="text-[11px] uppercase tracking-wide text-muted-foreground">{label}</span>
    </div>
  )
}

export function MatchScoreBadge({ score, showLabel = true }: { score?: number | null; showLabel?: boolean }) {
  if (score == null) {
    return <Badge variant="muted">{showLabel ? 'No match yet' : '—'}</Badge>
  }
  return (
    <Badge variant={scoreTone(score) as 'success' | 'warning' | 'destructive' | 'muted'}>
      {showLabel ? 'Match' : ''} {Math.round(score)}%
    </Badge>
  )
}

export function SkillChip({ name, tone = 'default', title }: { name: string; tone?: 'default' | 'success' | 'warning' | 'muted'; title?: string }) {
  const cls = {
    default: 'border-border bg-secondary/60 text-secondary-foreground',
    success: 'border-success/30 bg-success/10 text-success',
    warning: 'border-warning/30 bg-warning/10 text-warning',
    muted: 'border-border bg-transparent text-muted-foreground',
  }[tone]
  return (
    <span title={title} className={cn('inline-flex items-center rounded-md border px-2 py-0.5 text-xs font-medium', cls)}>
      {name}
    </span>
  )
}

export function MatchExplanation({ match, compact = false }: { match: MatchResult; compact?: boolean }) {
  const exp = match.explanation || {}
  const matched = match.matchedSkills ?? []
  const missing = match.missingSkills ?? []
  return (
    <div className="space-y-4">
      <div className="grid grid-cols-2 gap-3 sm:grid-cols-4">
        <ScoreCell label="Overall" value={match.overallScore} />
        <ScoreCell label="Skills" value={match.skillScore} />
        <ScoreCell label="Text similarity" value={match.textScore} />
        <ScoreCell label="Semantic" value={match.semanticScore ?? null} />
      </div>

      {matched.length > 0 && (
        <div className="space-y-1.5">
          <p className="text-xs font-medium uppercase tracking-wide text-muted-foreground">Matched skills</p>
          <div className="flex flex-wrap gap-1.5">
            {matched.map((s) => <SkillChip key={s.name} name={s.name} tone="success" />)}
          </div>
        </div>
      )}
      {missing.length > 0 && (
        <div className="space-y-1.5">
          <p className="text-xs font-medium uppercase tracking-wide text-muted-foreground">Missing or not evidenced</p>
          <div className="flex flex-wrap gap-1.5">
            {missing.map((s) => (
              <SkillChip key={s.name} name={s.name} tone="warning" title={s.required ? 'Required skill' : 'Preferred skill'} />
            ))}
          </div>
        </div>
      )}

      {!compact && exp.summary && (
        <p className="text-sm leading-relaxed text-muted-foreground">{exp.summary}</p>
      )}

      {!compact && Array.isArray(exp.relevant_projects) && exp.relevant_projects.length > 0 && (
        <div className="space-y-1.5">
          <p className="text-xs font-medium uppercase tracking-wide text-muted-foreground">Relevant projects</p>
          <ul className="space-y-1 text-sm">
            {exp.relevant_projects.map((p, i) => (
              <li key={i} className="flex items-start gap-2">
                <CheckCircle2 className="mt-0.5 h-3.5 w-3.5 shrink-0 text-primary" />
                <span>{typeof p === 'string' ? p : p.name}</span>
              </li>
            ))}
          </ul>
        </div>
      )}

      <div className="flex items-start gap-2 rounded-md border border-warning/30 bg-warning/5 p-3 text-xs text-muted-foreground">
        <ShieldAlert className="mt-0.5 h-4 w-4 shrink-0 text-warning" />
        <p>
          This score is decision support only. A human recruiter must review every application.
          Protected characteristics are not used. Engine: <span className="font-medium text-foreground">{match.engine}</span>.
        </p>
      </div>
    </div>
  )
}

function ScoreCell({ label, value }: { label: string; value?: number | null }) {
  return (
    <div className="rounded-md border bg-background/40 p-3">
      <p className="text-[11px] uppercase tracking-wide text-muted-foreground">{label}</p>
      <p className="mt-0.5 text-lg font-semibold tabular-nums">{value == null ? '—' : Math.round(value)}</p>
    </div>
  )
}

export function PageSkeleton() {
  return (
    <div className="space-y-4" aria-busy="true" aria-label="Loading">
      <Skeleton className="h-8 w-56" />
      <Skeleton className="h-4 w-80" />
      <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
        {[0, 1, 2, 3].map((i) => <Skeleton key={i} className="h-28" />)}
      </div>
      <Skeleton className="h-64" />
    </div>
  )
}

export function TableSkeleton({ rows = 6 }: { rows?: number }) {
  return (
    <div className="space-y-2" aria-busy="true" aria-label="Loading">
      {Array.from({ length: rows }).map((_, i) => <Skeleton key={i} className="h-12" />)}
    </div>
  )
}

export function StatCard({ label, value, hint, icon }: {
  label: string
  value: React.ReactNode
  hint?: string
  icon?: React.ReactNode
}) {
  return (
    <div className="surface p-4">
      <div className="flex items-center justify-between gap-2">
        <p className="text-xs font-medium uppercase tracking-wide text-muted-foreground">{label}</p>
        {icon && <span className="text-muted-foreground">{icon}</span>}
      </div>
      <p className="stat-value mt-2">{value}</p>
      {hint && <p className="mt-1 text-xs text-muted-foreground">{hint}</p>}
    </div>
  )
}

export function ListRow({ to, title, subtitle, right }: {
  to: string
  title: React.ReactNode
  subtitle?: React.ReactNode
  right?: React.ReactNode
}) {
  return (
    <Link
      to={to}
      className="flex items-center gap-3 rounded-lg border bg-card p-4 transition-colors hover:border-primary/40 hover:bg-secondary/30"
    >
      <div className="min-w-0 flex-1">
        <p className="truncate text-sm font-medium">{title}</p>
        {subtitle && <p className="mt-0.5 truncate text-xs text-muted-foreground">{subtitle}</p>}
      </div>
      {right}
      <ChevronRight className="h-4 w-4 shrink-0 text-muted-foreground" />
    </Link>
  )
}
