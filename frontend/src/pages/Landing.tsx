import { Link } from 'react-router-dom'
import {
  ArrowRight, BarChart3, Briefcase, CheckCircle2, FileSearch, GraduationCap,
  Scale, ShieldCheck, Sparkles, Users,
} from 'lucide-react'
import { Button } from '@/components/ui/button'
import { useAuth } from '@/context/AuthContext'

const FEATURES = [
  {
    icon: <FileSearch className="h-5 w-5" />,
    title: 'Explainable resume matching',
    body: 'Weighted skill overlap, text similarity and optional semantic similarity. Every score shows matched skills, gaps and a review reminder.',
  },
  {
    icon: <BarChart3 className="h-5 w-5" />,
    title: 'ATS compatibility analysis',
    body: 'Structure, keywords, readability and formatting checks with a clear breakdown and prioritized, actionable recommendations.',
  },
  {
    icon: <Briefcase className="h-5 w-5" />,
    title: 'Role-based workflows',
    body: 'Candidates search and apply. Recruiters publish jobs, filter applicants and move stages. Every action is audited.',
  },
  {
    icon: <GraduationCap className="h-5 w-5" />,
    title: 'Interview preparation',
    body: 'Role-specific technical, DSA, project and behavioral questions, plus a skill-gap learning roadmap with practice notes.',
  },
  {
    icon: <ShieldCheck className="h-5 w-5" />,
    title: 'Privacy by design',
    body: 'Processing requires candidate consent. Candidates can delete a resume and its analyses. Recruiters only see their own jobs.',
  },
  {
    icon: <Scale className="h-5 w-5" />,
    title: 'Humans decide',
    body: 'The platform never auto-rejects or auto-hires. Scores support review. Protected characteristics are excluded from matching.',
  },
]

const STEPS = [
  { n: '01', title: 'Candidate uploads a resume', body: 'PDF or DOCX with explicit consent. Text is extracted and parsed into structured sections and skills.' },
  { n: '02', title: 'Recruiter publishes a job', body: 'The job lists weighted required and preferred skills. Publishing makes it visible in job search.' },
  { n: '03', title: 'Both sides see the reasoning', body: 'Match scores come with matched skills, missing skills and an explanation. Recruiters review and decide.' },
]

export default function Landing() {
  const { user, homeFor } = useAuth()

  return (
    <div className="min-h-screen bg-background">
      <header className="sticky top-0 z-30 border-b bg-background/80 backdrop-blur">
        <div className="container flex h-16 items-center justify-between">
          <Link to="/" className="flex items-center gap-2.5">
            <span className="flex h-8 w-8 items-center justify-center rounded-lg bg-primary text-primary-foreground">
              <Sparkles className="h-4 w-4" />
            </span>
            <span className="text-base font-semibold tracking-tight">HireSense <span className="text-primary">AI</span></span>
          </Link>
          <nav className="flex items-center gap-2">
            {user ? (
              <Link to={homeFor()}><Button size="sm">Open dashboard</Button></Link>
            ) : (
              <>
                <Link to="/login"><Button variant="ghost" size="sm">Sign in</Button></Link>
                <Link to="/register"><Button size="sm">Create account</Button></Link>
              </>
            )}
          </nav>
        </div>
      </header>

      <section className="relative overflow-hidden border-b">
        <div className="grid-bg pointer-events-none absolute inset-0" aria-hidden />
        <div className="container relative py-20 sm:py-28">
          <div className="mx-auto max-w-3xl text-center">
            <span className="inline-flex items-center gap-2 rounded-full border bg-card px-3 py-1 text-xs text-muted-foreground">
              <ShieldCheck className="h-3.5 w-3.5 text-primary" />
              Explainable matching · No autonomous hiring decisions
            </span>
            <h1 className="mt-6 text-4xl font-semibold tracking-tight sm:text-5xl">
              Recruitment that shows its <span className="text-primary">reasoning</span>
            </h1>
            <p className="mx-auto mt-5 max-w-2xl text-base leading-relaxed text-muted-foreground">
              HireSense AI helps candidates understand how their resume fits a role and helps recruiters
              review applicants with transparent, skill-based match explanations. Every decision stays with a human.
            </p>
            <div className="mt-8 flex flex-wrap items-center justify-center gap-3">
              {user ? (
                <Link to={homeFor()}><Button size="lg">Open dashboard <ArrowRight /></Button></Link>
              ) : (
                <>
                  <Link to="/register"><Button size="lg">Get started free <ArrowRight /></Button></Link>
                  <Link to="/login"><Button size="lg" variant="outline">Sign in</Button></Link>
                </>
              )}
            </div>
          </div>
        </div>
      </section>

      <section className="border-b py-16">
        <div className="container">
          <div className="mb-10 max-w-2xl">
            <p className="text-xs font-semibold uppercase tracking-widest text-primary">How it works</p>
            <h2 className="mt-2 text-2xl font-semibold tracking-tight sm:text-3xl">From resume to review in three steps</h2>
          </div>
          <div className="grid gap-6 md:grid-cols-3">
            {STEPS.map((s) => (
              <div key={s.n} className="surface p-6">
                <p className="font-mono text-sm text-primary">{s.n}</p>
                <h3 className="mt-3 text-base font-semibold">{s.title}</h3>
                <p className="mt-2 text-sm leading-relaxed text-muted-foreground">{s.body}</p>
              </div>
            ))}
          </div>
        </div>
      </section>

      <section className="border-b py-16">
        <div className="container">
          <div className="mb-10 max-w-2xl">
            <p className="text-xs font-semibold uppercase tracking-widest text-primary">For candidates and recruiters</p>
            <h2 className="mt-2 text-2xl font-semibold tracking-tight sm:text-3xl">One platform, two focused workspaces</h2>
            <p className="mt-3 text-sm text-muted-foreground">An administrator workspace covers user management, content reports and audit logs.</p>
          </div>
          <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
            {FEATURES.map((f) => (
              <div key={f.title} className="surface p-5">
                <span className="flex h-9 w-9 items-center justify-center rounded-md bg-primary/12 text-primary">{f.icon}</span>
                <h3 className="mt-4 text-sm font-semibold">{f.title}</h3>
                <p className="mt-1.5 text-sm leading-relaxed text-muted-foreground">{f.body}</p>
              </div>
            ))}
          </div>
        </div>
      </section>

      <section className="py-16">
        <div className="container grid gap-8 lg:grid-cols-2">
          <div className="surface p-6">
            <div className="flex items-center gap-2 text-primary"><Users className="h-4 w-4" /><h3 className="text-sm font-semibold uppercase tracking-wide">Candidates</h3></div>
            <ul className="mt-4 space-y-2.5 text-sm">
              {['Upload PDF or DOCX resumes and pick a primary resume', 'See ATS score, breakdown and improvement tips', 'Preview your match before you apply', 'Track every application stage and interview', 'Generate interview questions and a learning roadmap'].map((t) => (
                <li key={t} className="flex items-start gap-2"><CheckCircle2 className="mt-0.5 h-4 w-4 shrink-0 text-success" /><span>{t}</span></li>
              ))}
            </ul>
            <Link to="/register" className="mt-5 inline-flex text-sm font-medium text-primary hover:underline">Create a candidate account →</Link>
          </div>
          <div className="surface p-6">
            <div className="flex items-center gap-2 text-accent"><Briefcase className="h-4 w-4" /><h3 className="text-sm font-semibold uppercase tracking-wide">Recruiters</h3></div>
            <ul className="mt-4 space-y-2.5 text-sm">
              {['Draft, publish and close jobs with weighted skills', 'Filter applicants by stage, name or skill', 'Read the match explanation for each applicant', 'Move stages, schedule interviews and add notes', 'Every change is recorded with an audit trail'].map((t) => (
                <li key={t} className="flex items-start gap-2"><CheckCircle2 className="mt-0.5 h-4 w-4 shrink-0 text-success" /><span>{t}</span></li>
              ))}
            </ul>
            <Link to="/register" className="mt-5 inline-flex text-sm font-medium text-primary hover:underline">Create a recruiter account →</Link>
          </div>
        </div>
      </section>

      <footer className="border-t py-8">
        <div className="container flex flex-col items-center justify-between gap-3 text-xs text-muted-foreground sm:flex-row">
          <p>© {new Date().getFullYear()} HireSense AI. Built for transparent, human-led recruitment.</p>
          <p>Spring Boot · FastAPI · React · PostgreSQL</p>
        </div>
      </footer>
    </div>
  )
}
