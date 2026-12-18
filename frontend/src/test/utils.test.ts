import { describe, expect, it } from 'vitest'
import { formatBytes, humanize, initials, parseDate, scoreTone } from '@/lib/utils'

describe('utils', () => {
  it('parses ISO strings and Jackson Instant arrays', () => {
    expect(parseDate('2026-01-15T10:30:00Z')?.toISOString()).toBe('2026-01-15T10:30:00.000Z')
    expect(parseDate([2026, 1, 15, 10, 30, 0])?.toISOString()).toBe('2026-01-15T10:30:00.000Z')
    expect(parseDate(null)).toBeNull()
    expect(parseDate('not-a-date')).toBeNull()
  })

  it('humanizes enum values', () => {
    expect(humanize('UNDER_REVIEW')).toBe('Under review')
    expect(humanize(null)).toBe('—')
  })

  it('builds initials from a full name', () => {
    expect(initials('Ada Lovelace')).toBe('AL')
    expect(initials('Grace')).toBe('G')
    expect(initials('')).toBe('?')
  })

  it('maps scores to tones', () => {
    expect(scoreTone(80)).toBe('success')
    expect(scoreTone(60)).toBe('warning')
    expect(scoreTone(20)).toBe('destructive')
    expect(scoreTone(null)).toBe('muted')
  })

  it('formats file sizes', () => {
    expect(formatBytes(2048)).toBe('2 KB')
    expect(formatBytes(2 * 1024 * 1024)).toBe('2.0 MB')
  })
})
