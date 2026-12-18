import { describe, expect, it } from 'vitest'
import { render, screen } from '@testing-library/react'
import { MatchExplanation, MatchScoreBadge, ScoreRing, StatusBadge } from '@/components/shared'
import type { MatchResult } from '@/lib/types'

const match: MatchResult = {
  overallScore: 78,
  skillScore: 80,
  textScore: 72,
  semanticScore: null,
  matchedSkills: [{ name: 'Java' }, { name: 'SQL' }],
  missingSkills: [{ name: 'Docker', required: true }],
  explanation: {
    summary: 'Strong overlap on backend skills.',
    relevant_projects: [{ name: 'Payments API', skills: ['Java'] }],
  },
  needsReview: true,
  engine: 'fallback',
}

describe('shared components', () => {
  it('shows the match score with a label', () => {
    render(<MatchScoreBadge score={78} />)
    expect(screen.getByText(/Match 78%/)).toBeInTheDocument()
  })

  it('shows a fallback label when no score exists', () => {
    render(<MatchScoreBadge score={null} />)
    expect(screen.getByText('No match yet')).toBeInTheDocument()
  })

  it('renders the score ring with an accessible label', () => {
    render(<ScoreRing score={84} />)
    expect(screen.getByRole('img', { name: 'ATS score: 84 out of 100' })).toBeInTheDocument()
  })

  it('renders a readable status label', () => {
    render(<StatusBadge status="INTERVIEW_SCHEDULED" />)
    expect(screen.getByText('Interview scheduled')).toBeInTheDocument()
  })

  it('explains matched and missing skills and reminds about human review', () => {
    render(<MatchExplanation match={match} />)
    expect(screen.getByText('Java')).toBeInTheDocument()
    expect(screen.getByText('Docker')).toBeInTheDocument()
    expect(screen.getByText(/human recruiter must review/i)).toBeInTheDocument()
    expect(screen.getByText('Payments API')).toBeInTheDocument()
    expect(screen.getByText('fallback')).toBeInTheDocument()
  })
})
