import * as React from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { Briefcase, Sparkles, UserRound } from 'lucide-react'
import { useAuth } from '@/context/AuthContext'
import { ApiError, errorMessage } from '@/lib/api'
import { Button } from '@/components/ui/button'
import { Field, Input } from '@/components/ui/form'
import { useToast } from '@/components/ui/toast'
import { cn } from '@/lib/utils'

export default function Register() {
  const { register, homeFor } = useAuth()
  const navigate = useNavigate()
  const toast = useToast()
  const [role, setRole] = React.useState<'CANDIDATE' | 'RECRUITER'>('CANDIDATE')
  const [fullName, setFullName] = React.useState('')
  const [email, setEmail] = React.useState('')
  const [password, setPassword] = React.useState('')
  const [companyName, setCompanyName] = React.useState('')
  const [error, setError] = React.useState<string | null>(null)
  const [fieldErrors, setFieldErrors] = React.useState<Record<string, string>>({})
  const [busy, setBusy] = React.useState(false)

  async function onSubmit(e: React.FormEvent) {
    e.preventDefault()
    setError(null)
    setFieldErrors({})
    if (password.length < 8 || !/[A-Za-z]/.test(password) || !/\d/.test(password)) {
      setFieldErrors({ password: 'Use at least 8 characters with one letter and one number.' })
      return
    }
    if (role === 'RECRUITER' && companyName.trim().length < 2) {
      setFieldErrors({ companyName: 'Enter your company name.' })
      return
    }
    setBusy(true)
    try {
      const user = await register({
        fullName: fullName.trim(),
        email: email.trim(),
        password,
        role,
        companyName: role === 'RECRUITER' ? companyName.trim() : undefined,
      })
      toast.success('Account created', role === 'CANDIDATE' ? 'Upload a resume to get started.' : 'Create your first job posting.')
      navigate(homeFor(user), { replace: true })
    } catch (err) {
      if (err instanceof ApiError && err.fields) setFieldErrors(err.fields)
      setError(errorMessage(err))
    } finally {
      setBusy(false)
    }
  }

  return (
    <div className="flex min-h-screen items-center justify-center px-4 py-12">
      <div className="w-full max-w-md">
        <Link to="/" className="mb-8 flex items-center justify-center gap-2.5">
          <span className="flex h-9 w-9 items-center justify-center rounded-lg bg-primary text-primary-foreground">
            <Sparkles className="h-4 w-4" />
          </span>
          <span className="text-lg font-semibold tracking-tight">HireSense <span className="text-primary">AI</span></span>
        </Link>
        <div className="surface p-6">
          <h1 className="text-xl font-semibold tracking-tight">Create your account</h1>
          <p className="mt-1 text-sm text-muted-foreground">Choose how you will use HireSense.</p>

          <div className="mt-5 grid grid-cols-2 gap-2" role="radiogroup" aria-label="Account type">
            <button
              type="button"
              role="radio"
              aria-checked={role === 'CANDIDATE'}
              onClick={() => setRole('CANDIDATE')}
              className={cn(
                'flex flex-col items-start gap-1.5 rounded-lg border p-3 text-left transition-colors',
                role === 'CANDIDATE' ? 'border-primary bg-primary/10' : 'hover:bg-secondary/50',
              )}
            >
              <UserRound className="h-4 w-4 text-primary" />
              <span className="text-sm font-medium">Candidate</span>
              <span className="text-[11px] text-muted-foreground">Analyze resumes and apply</span>
            </button>
            <button
              type="button"
              role="radio"
              aria-checked={role === 'RECRUITER'}
              onClick={() => setRole('RECRUITER')}
              className={cn(
                'flex flex-col items-start gap-1.5 rounded-lg border p-3 text-left transition-colors',
                role === 'RECRUITER' ? 'border-primary bg-primary/10' : 'hover:bg-secondary/50',
              )}
            >
              <Briefcase className="h-4 w-4 text-accent" />
              <span className="text-sm font-medium">Recruiter</span>
              <span className="text-[11px] text-muted-foreground">Post jobs and review applicants</span>
            </button>
          </div>

          <form className="mt-5 space-y-4" onSubmit={onSubmit} noValidate>
            <Field label="Full name" htmlFor="fullName" error={fieldErrors.fullName}>
              <Input id="fullName" autoComplete="name" required maxLength={150} value={fullName} onChange={(e) => setFullName(e.target.value)} placeholder="Ada Lovelace" />
            </Field>
            {role === 'RECRUITER' && (
              <Field label="Company name" htmlFor="companyName" error={fieldErrors.companyName}>
                <Input id="companyName" autoComplete="organization" required maxLength={160} value={companyName} onChange={(e) => setCompanyName(e.target.value)} placeholder="Northwind Labs" />
              </Field>
            )}
            <Field label="Email" htmlFor="email" error={fieldErrors.email}>
              <Input id="email" type="email" autoComplete="email" required value={email} onChange={(e) => setEmail(e.target.value)} placeholder="you@example.com" />
            </Field>
            <Field label="Password" htmlFor="password" error={fieldErrors.password} hint="At least 8 characters, with one letter and one number.">
              <Input id="password" type="password" autoComplete="new-password" required value={password} onChange={(e) => setPassword(e.target.value)} placeholder="••••••••" />
            </Field>
            {error && <p className="rounded-md border border-destructive/30 bg-destructive/10 px-3 py-2 text-xs text-destructive" role="alert">{error}</p>}
            <Button type="submit" className="w-full" loading={busy} disabled={!fullName || !email || !password}>
              Create {role === 'CANDIDATE' ? 'candidate' : 'recruiter'} account
            </Button>
          </form>
          <p className="mt-5 text-center text-sm text-muted-foreground">
            Already have an account? <Link to="/login" className="font-medium text-primary hover:underline">Sign in</Link>
          </p>
        </div>
      </div>
    </div>
  )
}
