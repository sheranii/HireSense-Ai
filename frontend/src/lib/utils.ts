import { clsx, type ClassValue } from 'clsx'
import { twMerge } from 'tailwind-merge'

export function cn(...inputs: ClassValue[]) {
  return twMerge(clsx(inputs))
}

export function formatDate(value?: string | number[] | null, withTime = false) {
  if (!value) return '—'
  const d = parseDate(value)
  if (!d) return '—'
  return d.toLocaleDateString(undefined, {
    year: 'numeric', month: 'short', day: 'numeric',
    ...(withTime ? { hour: '2-digit', minute: '2-digit' } : {}),
  })
}

export function parseDate(value?: string | number[] | null): Date | null {
  if (!value) return null
  if (Array.isArray(value)) {
    // Jackson may serialise Instant as [year, month, day, hour, minute, ...]
    const [y, mo, d, h = 0, mi = 0, s = 0] = value
    return new Date(Date.UTC(y, mo - 1, d, h, mi, s))
  }
  const d = new Date(value)
  return isNaN(d.getTime()) ? null : d
}

export function relativeTime(value?: string | number[] | null) {
  const d = parseDate(value)
  if (!d) return '—'
  const diff = d.getTime() - Date.now()
  const abs = Math.abs(diff)
  const units: [Intl.RelativeTimeFormatUnit, number][] = [
    ['year', 31_536_000_000], ['month', 2_592_000_000], ['day', 86_400_000],
    ['hour', 3_600_000], ['minute', 60_000],
  ]
  const rtf = new Intl.RelativeTimeFormat(undefined, { numeric: 'auto' })
  for (const [unit, ms] of units) {
    if (abs >= ms) return rtf.format(Math.round(diff / ms), unit)
  }
  return 'just now'
}

export function formatBytes(bytes?: number) {
  if (!bytes) return '0 KB'
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(0)} KB`
  return `${(bytes / (1024 * 1024)).toFixed(1)} MB`
}

export function humanize(value?: string | null) {
  if (!value) return '—'
  return value.replace(/_/g, ' ').toLowerCase().replace(/^\w/, (c) => c.toUpperCase())
}

export function initials(name?: string) {
  if (!name) return '?'
  return name.split(/\s+/).filter(Boolean).slice(0, 2).map((p) => p[0]?.toUpperCase()).join('')
}

export function scoreTone(score?: number | null) {
  if (score == null) return 'muted'
  if (score >= 75) return 'success'
  if (score >= 50) return 'warning'
  return 'destructive'
}
