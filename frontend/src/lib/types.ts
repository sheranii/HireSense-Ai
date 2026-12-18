export interface JobSummary {
  id: string
  title: string
  company: string
  location?: string | null
  remote: boolean
  employmentType: string
  experienceLevel: string
  status: string
  publishedAt?: string
  createdAt?: string
  updatedAt?: string
  applicationCount?: number
  skills?: string[]
}

export interface JobSkill {
  id?: number
  name: string
  category?: string
  weight: number
  required: boolean
}

export interface JobDetail extends Omit<JobSummary, 'skills'> {
  description: string
  responsibilities?: string | null
  minSalary?: number | null
  maxSalary?: number | null
  currency?: string
  recruiterId?: string
  skills: JobSkill[]
}

export interface MatchSkill {
  name: string
  required?: boolean
  weight?: number
  evidence?: string
}

export interface MatchResult {
  overallScore: number
  skillScore: number
  textScore: number
  semanticScore?: number | null
  matchedSkills: MatchSkill[]
  missingSkills: MatchSkill[]
  explanation: {
    summary?: string
    matched_skills?: string[]
    missing_skills?: string[]
    relevant_projects?: { name: string; skills?: string[] }[] | string[]
    needs_manual_review?: string[]
    shared_keywords?: string[]
    method?: string
    weights?: { skills: number; text: number }
    privacy?: string
    disclaimer?: string
  }
  needsReview: boolean
  engine: string
  createdAt?: string
}

export interface AnalysisDimension {
  label: string
  score: number
  max: number
  notes: string[]
}

export interface ResumeAnalysis {
  id: string
  atsScore: number
  jobId?: string | null
  breakdown: Record<string, AnalysisDimension | string>
  recommendations: { title: string; detail: string; priority: string }[]
  engine?: string
  createdAt?: string
}

export interface ParsedResume {
  engine?: string
  contact?: { email?: string | null; phone?: string | null; links?: string[] }
  summary?: string | null
  skills?: string[]
  education?: { institution?: string; degree?: string | null; start_year?: string | null; end_year?: string | null; details?: string }[]
  experience?: { title?: string; company?: string; start_date?: string | null; end_date?: string | null; highlights?: string[] }[]
  projects?: { name?: string; description?: string; technologies?: string[] }[]
  certifications?: string[]
  achievements?: string[]
}

export interface Resume {
  id: string
  fileName: string
  contentType: string
  fileSize: number
  isPrimary: boolean
  createdAt: string
  hasText?: boolean
  latestScore?: number | null
  parsedData?: ParsedResume | null
  latestAnalysis?: ResumeAnalysis | null
}

export interface ApplicationRow {
  id: string
  status: string
  createdAt: string
  updatedAt?: string
  matchScore?: number | null
  candidate: { id: string; fullName: string; email: string }
  job: { id: string; title: string; company: string; location?: string; status?: string; recruiterId?: string }
  resume: { id: string; fileName: string }
  matchedSkills?: MatchSkill[]
  missingSkills?: MatchSkill[]
  needsReview?: boolean
  coverLetter?: string | null
  resumeText?: string | null
  parsedResume?: ParsedResume | null
  allowedNextStatuses?: string[]
  history?: { id: number; fromStatus?: string | null; toStatus: string; note?: string | null; createdAt: string }[]
  match?: MatchResult
}

export interface InterviewRow {
  id: string
  applicationId: string
  jobId: string
  jobTitle: string
  candidateId: string
  candidateName: string
  scheduledAt: string
  durationMinutes: number
  mode: string
  locationOrLink?: string | null
  notes?: string | null
  status: string
  createdAt: string
}

export interface Question {
  id?: string
  category: string
  question: string
  suggestedAnswer: string
  explanation?: string | null
  difficulty: string
}
