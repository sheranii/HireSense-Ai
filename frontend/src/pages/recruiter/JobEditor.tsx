import * as React from 'react'
import { useNavigate, useParams } from 'react-router-dom'
import { Plus, Save, X } from 'lucide-react'
import { api, ApiError, errorMessage } from '@/lib/api'
import type { JobDetail } from '@/lib/types'
import { Button } from '@/components/ui/button'
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card'
import { Field, Input, Select, Textarea } from '@/components/ui/form'
import { Skeleton } from '@/components/ui/feedback'
import { useToast } from '@/components/ui/toast'
import { BackLink, PageHeader, StatusBadge } from '@/components/shared'

interface SkillRow {
  name: string
  weight: string
  required: boolean
}

interface TaxonomySkill { id: number; name: string; category: string }
interface RecruiterProfile { companyName?: string | null }

const EMPLOYMENT_TYPES = ['FULL_TIME', 'PART_TIME', 'CONTRACT', 'INTERNSHIP']
const LEVELS = ['INTERN', 'JUNIOR', 'MID', 'SENIOR', 'LEAD']

export default function JobEditor() {
  const { id } = useParams<{ id: string }>()
  const isEdit = !!id
  const navigate = useNavigate()
  const toast = useToast()

  const [loading, setLoading] = React.useState(true)
  const [saving, setSaving] = React.useState(false)
  const [error, setError] = React.useState<string | null>(null)
  const [status, setStatus] = React.useState<string>('DRAFT')

  const [title, setTitle] = React.useState('')
  const [company, setCompany] = React.useState('')
  const [description, setDescription] = React.useState('')
  const [responsibilities, setResponsibilities] = React.useState('')
  const [location, setLocation] = React.useState('')
  const [remote, setRemote] = React.useState(false)
  const [employmentType, setEmploymentType] = React.useState('FULL_TIME')
  const [experienceLevel, setExperienceLevel] = React.useState('MID')
  const [minSalary, setMinSalary] = React.useState('')
  const [maxSalary, setMaxSalary] = React.useState('')
  const [currency, setCurrency] = React.useState('USD')
  const [skills, setSkills] = React.useState<SkillRow[]>([])

  const [taxonomy, setTaxonomy] = React.useState<TaxonomySkill[]>([])
  const [newSkill, setNewSkill] = React.useState('')
  const [newWeight, setNewWeight] = React.useState('1')
  const [newRequired, setNewRequired] = React.useState(true)

  React.useEffect(() => {
    let cancelled = false
    async function init() {
      setLoading(true)
      try {
        const [tax, profile] = await Promise.all([
          api.get<TaxonomySkill[]>('/jobs/skills/taxonomy', { auth: false }),
          api.get<RecruiterProfile>('/profile').catch(() => ({} as RecruiterProfile)),
        ])
        if (cancelled) return
        setTaxonomy(tax)
        if (isEdit && id) {
          const job = await api.get<JobDetail>(`/jobs/${id}`)
          if (cancelled) return
          setTitle(job.title)
          setCompany(job.company)
          setDescription(job.description)
          setResponsibilities(job.responsibilities ?? '')
          setLocation(job.location ?? '')
          setRemote(!!job.remote)
          setEmploymentType(job.employmentType || 'FULL_TIME')
          setExperienceLevel(job.experienceLevel || 'MID')
          setMinSalary(job.minSalary != null ? String(job.minSalary) : '')
          setMaxSalary(job.maxSalary != null ? String(job.maxSalary) : '')
          setCurrency(job.currency || 'USD')
          setStatus(job.status || 'DRAFT')
          setSkills((job.skills ?? []).map((s) => ({ name: s.name, weight: String(s.weight ?? 1), required: !!s.required })))
        } else if (profile?.companyName) {
          setCompany(profile.companyName)
        }
      } catch (err) {
        if (!cancelled) setError(errorMessage(err))
      } finally {
        if (!cancelled) setLoading(false)
      }
    }
    void init()
    return () => { cancelled = true }
  }, [id, isEdit])

  function addSkill(e?: React.FormEvent) {
    e?.preventDefault()
    const name = newSkill.trim()
    if (!name) return
    if (skills.length >= 25) { toast.error('Too many skills', 'A job can list up to 25 skills.'); return }
    if (skills.some((s) => s.name.toLowerCase() === name.toLowerCase())) { toast.info('Skill already listed'); return }
    const w = Number(newWeight)
    const weight = Number.isFinite(w) ? Math.max(0.1, Math.min(3, w)) : 1
    setSkills([...skills, { name, weight: String(weight), required: newRequired }])
    setNewSkill('')
    setNewWeight('1')
  }

  function updateSkill(index: number, patch: Partial<SkillRow>) {
    setSkills((prev) => prev.map((s, i) => (i === index ? { ...s, ...patch } : s)))
  }

  async function save(e: React.FormEvent) {
    e.preventDefault()
    setError(null)
    if (title.trim().length < 3) { setError('Title is required.'); return }
    if (!company.trim()) { setError('Company is required.'); return }
    if (description.trim().length < 40) { setError('Description must be at least 40 characters.'); return }
    if (skills.length === 0) { setError('Add at least one skill so the match score can work.'); return }
    if (!/^[A-Za-z]{3}$/.test(currency)) { setError('Currency must be a 3-letter code, e.g. USD or EUR.'); return }
    const min = minSalary === '' ? null : Number(minSalary)
    const max = maxSalary === '' ? null : Number(maxSalary)
    if (min != null && max != null && max < min) { setError('Maximum salary cannot be less than minimum salary.'); return }

    const payload = {
      title: title.trim(),
      company: company.trim(),
      description: description.trim(),
      responsibilities: responsibilities.trim() || null,
      location: location.trim() || null,
      remote,
      employmentType,
      experienceLevel,
      minSalary: min,
      maxSalary: max,
      currency: currency.toUpperCase(),
      skills: skills.map((s) => ({
        name: s.name,
        weight: Math.max(0.1, Math.min(3, Number(s.weight) || 1)),
        required: s.required,
      })),
    }

    setSaving(true)
    try {
      if (isEdit && id) {
        await api.put(`/jobs/${id}`, payload)
        toast.success('Job updated')
        navigate('/recruiter/jobs')
      } else {
        const created = await api.post<{ id: string }>('/jobs', payload)
        toast.success('Draft created', 'Review it and publish when ready.')
        navigate(`/recruiter/jobs/${created.id}/edit`)
      }
    } catch (err) {
      if (err instanceof ApiError && err.fields) setError(Object.values(err.fields).join(' '))
      else setError(errorMessage(err))
    } finally {
      setSaving(false)
    }
  }

  if (loading) {
    return (
      <div className="space-y-4">
        <Skeleton className="h-8 w-56" />
        <Skeleton className="h-64" />
        <Skeleton className="h-48" />
      </div>
    )
  }

  return (
    <div>
      <BackLink to="/recruiter/jobs">Back to my jobs</BackLink>
      <PageHeader
        title={isEdit ? 'Edit job' : 'Post a new job'}
        description={isEdit ? 'Changes apply immediately. Applicants see the updated details.' : 'Save as a draft first. Publish it from the My jobs page when it is ready.'}
        actions={isEdit ? <StatusBadge status={status} /> : undefined}
      />

      <form onSubmit={save} className="space-y-6">
        <Card>
          <CardHeader><CardTitle>Role basics</CardTitle></CardHeader>
          <CardContent className="space-y-4">
            <div className="grid gap-4 sm:grid-cols-2">
              <Field label="Job title" htmlFor="j-title">
                <Input id="j-title" value={title} onChange={(e) => setTitle(e.target.value)} maxLength={160} required placeholder="Backend Engineer (Java)" />
              </Field>
              <Field label="Company" htmlFor="j-company">
                <Input id="j-company" value={company} onChange={(e) => setCompany(e.target.value)} maxLength={160} required />
              </Field>
              <Field label="Location" htmlFor="j-location">
                <Input id="j-location" value={location} onChange={(e) => setLocation(e.target.value)} maxLength={120} placeholder="Berlin, Germany" />
              </Field>
              <div className="grid grid-cols-2 gap-4">
                <Field label="Employment type" htmlFor="j-type">
                  <Select id="j-type" value={employmentType} onChange={(e) => setEmploymentType(e.target.value)}>
                    {EMPLOYMENT_TYPES.map((t) => <option key={t} value={t}>{t.replace('_', ' ').toLowerCase()}</option>)}
                  </Select>
                </Field>
                <Field label="Experience level" htmlFor="j-level">
                  <Select id="j-level" value={experienceLevel} onChange={(e) => setExperienceLevel(e.target.value)}>
                    {LEVELS.map((l) => <option key={l} value={l}>{l.charAt(0) + l.slice(1).toLowerCase()}</option>)}
                  </Select>
                </Field>
              </div>
            </div>
            <label className="flex items-center gap-2 text-sm">
              <input type="checkbox" checked={remote} onChange={(e) => setRemote(e.target.checked)} className="h-4 w-4 accent-[hsl(var(--primary))]" />
              This role can be done remotely
            </label>
            <div className="grid gap-4 sm:grid-cols-3">
              <Field label="Minimum salary (optional)" htmlFor="j-min">
                <Input id="j-min" type="number" min={0} max={10000000} value={minSalary} onChange={(e) => setMinSalary(e.target.value)} placeholder="60000" />
              </Field>
              <Field label="Maximum salary (optional)" htmlFor="j-max">
                <Input id="j-max" type="number" min={0} max={10000000} value={maxSalary} onChange={(e) => setMaxSalary(e.target.value)} placeholder="85000" />
              </Field>
              <Field label="Currency" htmlFor="j-currency">
                <Input id="j-currency" value={currency} onChange={(e) => setCurrency(e.target.value.toUpperCase())} maxLength={3} placeholder="USD" />
              </Field>
            </div>
          </CardContent>
        </Card>

        <Card>
          <CardHeader><CardTitle>Description</CardTitle></CardHeader>
          <CardContent className="space-y-4">
            <Field label="Job description" htmlFor="j-desc" hint="At least 40 characters. Describe the role, the team and the work. Do not include requirements about protected characteristics.">
              <Textarea id="j-desc" value={description} onChange={(e) => setDescription(e.target.value)} maxLength={12000} required className="min-h-[160px]" placeholder="Design and build REST APIs with Java and Spring Boot…" />
            </Field>
            <Field label="Responsibilities (optional)" htmlFor="j-resp">
              <Textarea id="j-resp" value={responsibilities} onChange={(e) => setResponsibilities(e.target.value)} maxLength={4000} placeholder="Build APIs, review code, monitor production" />
            </Field>
          </CardContent>
        </Card>

        <Card>
          <CardHeader><CardTitle>Skills and weights</CardTitle></CardHeader>
          <CardContent className="space-y-4">
            <p className="text-xs text-muted-foreground">
              Match scores use these skills. Weight runs from 0.1 to 3.0; required skills count more than preferred skills.
            </p>

            <div className="flex flex-col gap-2.5 rounded-lg border bg-secondary/20 p-3 sm:flex-row sm:items-end">
              <Field label="Skill" htmlFor="j-skill-name" className="flex-1">
                <Input
                  id="j-skill-name"
                  list="skill-taxonomy"
                  value={newSkill}
                  onChange={(e) => setNewSkill(e.target.value)}
                  onKeyDown={(e) => { if (e.key === 'Enter') { e.preventDefault(); addSkill() } }}
                  maxLength={80}
                  placeholder="Start typing, e.g. Java"
                />
                <datalist id="skill-taxonomy">
                  {taxonomy.map((t) => <option key={t.id} value={t.name}>{t.category}</option>)}
                </datalist>
              </Field>
              <Field label="Weight" htmlFor="j-skill-weight" className="w-full sm:w-24">
                <Input id="j-skill-weight" type="number" min={0.1} max={3} step={0.1} value={newWeight} onChange={(e) => setNewWeight(e.target.value)} />
              </Field>
              <label className="flex h-9 items-center gap-2 text-sm">
                <input type="checkbox" checked={newRequired} onChange={(e) => setNewRequired(e.target.checked)} className="h-4 w-4 accent-[hsl(var(--primary))]" />
                Required
              </label>
              <Button type="button" variant="outline" onClick={() => addSkill()}><Plus /> Add skill</Button>
            </div>

            {skills.length === 0 ? (
              <p className="rounded-lg border border-dashed p-4 text-center text-sm text-muted-foreground">No skills yet. Add at least one skill.</p>
            ) : (
              <ul className="space-y-2">
                {skills.map((s, index) => (
                  <li key={s.name} className="flex flex-col gap-2 rounded-lg border p-3 sm:flex-row sm:items-center">
                    <span className="min-w-0 flex-1 text-sm font-medium">{s.name}</span>
                    <div className="flex flex-wrap items-center gap-3">
                      <label className="flex items-center gap-1.5 text-xs text-muted-foreground">
                        Weight
                        <Input
                          type="number"
                          min={0.1}
                          max={3}
                          step={0.1}
                          value={s.weight}
                          onChange={(e) => updateSkill(index, { weight: e.target.value })}
                          className="h-8 w-20"
                          aria-label={`Weight for ${s.name}`}
                        />
                      </label>
                      <label className="flex items-center gap-1.5 text-xs">
                        <input type="checkbox" checked={s.required} onChange={(e) => updateSkill(index, { required: e.target.checked })} className="h-4 w-4 accent-[hsl(var(--primary))]" />
                        Required
                      </label>
                      <Button type="button" variant="ghost" size="icon" className="h-8 w-8 text-muted-foreground hover:text-destructive" onClick={() => setSkills((prev) => prev.filter((_, i) => i !== index))} aria-label={`Remove ${s.name}`}>
                        <X />
                      </Button>
                    </div>
                  </li>
                ))}
              </ul>
            )}
          </CardContent>
        </Card>

        {error && <p className="rounded-md border border-destructive/30 bg-destructive/10 px-3 py-2 text-sm text-destructive" role="alert">{error}</p>}

        <div className="flex flex-wrap justify-end gap-2">
          <Button type="button" variant="outline" onClick={() => navigate('/recruiter/jobs')}>Cancel</Button>
          <Button type="submit" loading={saving}><Save /> {isEdit ? 'Save changes' : 'Create draft'}</Button>
        </div>
      </form>
    </div>
  )
}
