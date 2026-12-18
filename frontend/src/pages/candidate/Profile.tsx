import * as React from 'react'
import { Plus, X } from 'lucide-react'
import { api, errorMessage } from '@/lib/api'
import { useAuth } from '@/context/AuthContext'
import { Button } from '@/components/ui/button'
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card'
import { Field, Input, Select, Textarea } from '@/components/ui/form'
import { Skeleton } from '@/components/ui/feedback'
import { useToast } from '@/components/ui/toast'
import { PageHeader, SkillChip } from '@/components/shared'

interface CandidateProfile {
  headline?: string | null
  location?: string | null
  bio?: string | null
  yearsExperience?: number | null
  phone?: string | null
  linkedinUrl?: string | null
  githubUrl?: string | null
}

interface SkillEntry {
  name: string
  category?: string
  proficiency?: string
  source?: string
}

const LEVELS = ['BEGINNER', 'INTERMEDIATE', 'ADVANCED', 'EXPERT']

export default function CandidateProfile() {
  const { user, refreshUser } = useAuth()
  const toast = useToast()
  const [loading, setLoading] = React.useState(true)
  const [saving, setSaving] = React.useState(false)
  const [fullName, setFullName] = React.useState(user?.fullName ?? '')
  const [form, setForm] = React.useState<CandidateProfile>({})
  const [skills, setSkills] = React.useState<SkillEntry[]>([])
  const [newSkill, setNewSkill] = React.useState('')
  const [newLevel, setNewLevel] = React.useState('INTERMEDIATE')
  const [skillBusy, setSkillBusy] = React.useState(false)

  React.useEffect(() => {
    let cancelled = false
    Promise.all([
      api.get<CandidateProfile>('/profile'),
      api.get<SkillEntry[]>('/candidates/me/skills'),
    ]).then(([p, s]) => {
      if (cancelled) return
      setForm(p ?? {})
      setSkills(s)
    }).catch((err) => {
      if (!cancelled) toast.error('Could not load profile', errorMessage(err))
    }).finally(() => { if (!cancelled) setLoading(false) })
    return () => { cancelled = true }
  }, [toast])

  React.useEffect(() => { if (user?.fullName) setFullName(user.fullName) }, [user?.fullName])

  async function saveProfile(e: React.FormEvent) {
    e.preventDefault()
    setSaving(true)
    try {
      await api.patch('/profile', {
        fullName: fullName.trim(),
        headline: form.headline ?? '',
        location: form.location ?? '',
        bio: form.bio ?? '',
        yearsExperience: form.yearsExperience == null || form.yearsExperience as unknown === '' ? null : Number(form.yearsExperience),
        phone: form.phone ?? '',
        linkedinUrl: form.linkedinUrl ?? '',
        githubUrl: form.githubUrl ?? '',
      })
      await refreshUser()
      toast.success('Profile updated')
    } catch (err) {
      toast.error('Could not update profile', errorMessage(err))
    } finally {
      setSaving(false)
    }
  }

  function manualSkills() {
    return skills.filter((s) => s.source === 'MANUAL').map((s) => ({ name: s.name, proficiency: s.proficiency || 'INTERMEDIATE' }))
  }

  async function saveSkills(nextManual: { name: string; proficiency: string }[]) {
    setSkillBusy(true)
    try {
      const updated = await api.put<SkillEntry[]>('/candidates/me/skills', { skills: nextManual })
      setSkills(updated)
      toast.success('Skills updated')
    } catch (err) {
      toast.error('Could not update skills', errorMessage(err))
    } finally {
      setSkillBusy(false)
    }
  }

  async function addSkill(e: React.FormEvent) {
    e.preventDefault()
    const name = newSkill.trim()
    if (!name) return
    const existing = manualSkills()
    if (existing.some((s) => s.name.toLowerCase() === name.toLowerCase())) {
      toast.info('Skill already added')
      return
    }
    await saveSkills([...existing, { name, proficiency: newLevel }])
    setNewSkill('')
  }

  async function removeSkill(name: string) {
    await saveSkills(manualSkills().filter((s) => s.name.toLowerCase() !== name.toLowerCase()))
  }

  if (loading) return <div className="space-y-4"><Skeleton className="h-8 w-48" /><Skeleton className="h-64" /><Skeleton className="h-40" /></div>

  const manual = skills.filter((s) => s.source === 'MANUAL')
  const fromResume = skills.filter((s) => s.source !== 'MANUAL')

  return (
    <div>
      <PageHeader title="Profile" description="Your details and skills are used for job recommendations and skill-gap analysis." />

      <div className="grid gap-6 lg:grid-cols-3">
        <form onSubmit={saveProfile} className="lg:col-span-2">
          <Card>
            <CardHeader><CardTitle>Personal details</CardTitle></CardHeader>
            <CardContent className="space-y-4">
              <div className="grid gap-4 sm:grid-cols-2">
                <Field label="Full name" htmlFor="p-name">
                  <Input id="p-name" value={fullName} onChange={(e) => setFullName(e.target.value)} maxLength={150} required />
                </Field>
                <Field label="Email" htmlFor="p-email" hint="Email cannot be changed here.">
                  <Input id="p-email" value={user?.email ?? ''} disabled />
                </Field>
                <Field label="Headline" htmlFor="p-headline">
                  <Input id="p-headline" value={form.headline ?? ''} onChange={(e) => setForm({ ...form, headline: e.target.value })} maxLength={160} placeholder="Backend developer focused on Java and SQL" />
                </Field>
                <Field label="Location" htmlFor="p-location">
                  <Input id="p-location" value={form.location ?? ''} onChange={(e) => setForm({ ...form, location: e.target.value })} maxLength={120} placeholder="Berlin, Germany" />
                </Field>
                <Field label="Years of experience" htmlFor="p-years">
                  <Input id="p-years" type="number" min={0} max={60} step="0.5" value={form.yearsExperience ?? ''} onChange={(e) => setForm({ ...form, yearsExperience: e.target.value === '' ? null : Number(e.target.value) })} />
                </Field>
                <Field label="Phone" htmlFor="p-phone">
                  <Input id="p-phone" value={form.phone ?? ''} onChange={(e) => setForm({ ...form, phone: e.target.value })} maxLength={40} />
                </Field>
                <Field label="LinkedIn URL" htmlFor="p-linkedin">
                  <Input id="p-linkedin" value={form.linkedinUrl ?? ''} onChange={(e) => setForm({ ...form, linkedinUrl: e.target.value })} maxLength={255} placeholder="https://linkedin.com/in/…" />
                </Field>
                <Field label="GitHub URL" htmlFor="p-github">
                  <Input id="p-github" value={form.githubUrl ?? ''} onChange={(e) => setForm({ ...form, githubUrl: e.target.value })} maxLength={255} placeholder="https://github.com/…" />
                </Field>
              </div>
              <Field label="Short bio" htmlFor="p-bio">
                <Textarea id="p-bio" value={form.bio ?? ''} onChange={(e) => setForm({ ...form, bio: e.target.value })} maxLength={2000} placeholder="A short summary of your experience and what you are looking for." />
              </Field>
              <div className="flex justify-end">
                <Button type="submit" loading={saving}>Save profile</Button>
              </div>
            </CardContent>
          </Card>
        </form>

        <div className="space-y-6">
          <Card>
            <CardHeader><CardTitle>Skills</CardTitle></CardHeader>
            <CardContent className="space-y-4">
              <form onSubmit={addSkill} className="space-y-2.5">
                <div className="flex gap-2">
                  <Input value={newSkill} onChange={(e) => setNewSkill(e.target.value)} maxLength={80} placeholder="Add a skill, e.g. Docker" aria-label="New skill" />
                  <Button type="submit" size="icon" loading={skillBusy} disabled={!newSkill.trim()} aria-label="Add skill"><Plus /></Button>
                </div>
                <Select value={newLevel} onChange={(e) => setNewLevel(e.target.value)} aria-label="Proficiency">
                  {LEVELS.map((l) => <option key={l} value={l}>{l.charAt(0) + l.slice(1).toLowerCase()}</option>)}
                </Select>
              </form>

              {manual.length > 0 && (
                <div className="space-y-1.5">
                  <p className="text-xs font-medium uppercase tracking-wide text-muted-foreground">Added by you</p>
                  <div className="flex flex-wrap gap-1.5">
                    {manual.map((s) => (
                      <span key={s.name} className="inline-flex items-center gap-1 rounded-md border bg-secondary/60 px-2 py-0.5 text-xs font-medium">
                        {s.name}
                        <span className="text-[10px] text-muted-foreground">{s.proficiency?.toLowerCase()}</span>
                        <button onClick={() => void removeSkill(s.name)} className="text-muted-foreground hover:text-destructive" aria-label={`Remove ${s.name}`}>
                          <X className="h-3 w-3" />
                        </button>
                      </span>
                    ))}
                  </div>
                </div>
              )}

              {fromResume.length > 0 && (
                <div className="space-y-1.5">
                  <p className="text-xs font-medium uppercase tracking-wide text-muted-foreground">Detected from your resume</p>
                  <div className="flex flex-wrap gap-1.5">{fromResume.map((s) => <SkillChip key={s.name} name={s.name} tone="muted" />)}</div>
                  <p className="text-xs text-muted-foreground">These update when you upload or delete a resume.</p>
                </div>
              )}
              {skills.length === 0 && <p className="text-sm text-muted-foreground">No skills yet. Add skills or upload a resume.</p>}
            </CardContent>
          </Card>
        </div>
      </div>
    </div>
  )
}
