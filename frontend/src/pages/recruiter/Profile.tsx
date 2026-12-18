import * as React from 'react'
import { api, errorMessage } from '@/lib/api'
import { useAuth } from '@/context/AuthContext'
import { Button } from '@/components/ui/button'
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card'
import { Field, Input } from '@/components/ui/form'
import { Skeleton } from '@/components/ui/feedback'
import { useToast } from '@/components/ui/toast'
import { PageHeader } from '@/components/shared'

interface RecruiterProfile {
  companyName?: string | null
  jobTitle?: string | null
  companyWebsite?: string | null
  fullName?: string
  email?: string
}

export default function RecruiterProfilePage() {
  const { user, refreshUser } = useAuth()
  const toast = useToast()
  const [loading, setLoading] = React.useState(true)
  const [saving, setSaving] = React.useState(false)
  const [fullName, setFullName] = React.useState(user?.fullName ?? '')
  const [form, setForm] = React.useState<RecruiterProfile>({})

  React.useEffect(() => {
    let cancelled = false
    api.get<RecruiterProfile>('/profile')
      .then((p) => {
        if (cancelled) return
        setForm(p ?? {})
        if (p?.fullName) setFullName(p.fullName)
      })
      .catch((err) => { if (!cancelled) toast.error('Could not load profile', errorMessage(err)) })
      .finally(() => { if (!cancelled) setLoading(false) })
    return () => { cancelled = true }
  }, [toast])

  async function save(e: React.FormEvent) {
    e.preventDefault()
    setSaving(true)
    try {
      await api.patch('/profile', {
        fullName: fullName.trim(),
        companyName: form.companyName ?? '',
        jobTitle: form.jobTitle ?? '',
        companyWebsite: form.companyWebsite ?? '',
      })
      await refreshUser()
      toast.success('Profile updated')
    } catch (err) {
      toast.error('Could not update profile', errorMessage(err))
    } finally {
      setSaving(false)
    }
  }

  if (loading) return <div className="space-y-4"><Skeleton className="h-8 w-48" /><Skeleton className="h-64" /></div>

  return (
    <div>
      <PageHeader title="Recruiter profile" description="Your name and company details shown on your job postings and account." />
      <form onSubmit={save} className="max-w-2xl">
        <Card>
          <CardHeader><CardTitle>Account and company</CardTitle></CardHeader>
          <CardContent className="space-y-4">
            <div className="grid gap-4 sm:grid-cols-2">
              <Field label="Full name" htmlFor="r-name">
                <Input id="r-name" value={fullName} onChange={(e) => setFullName(e.target.value)} maxLength={150} required />
              </Field>
              <Field label="Email" htmlFor="r-email" hint="Email cannot be changed here.">
                <Input id="r-email" value={user?.email ?? ''} disabled />
              </Field>
              <Field label="Company name" htmlFor="r-company">
                <Input id="r-company" value={form.companyName ?? ''} onChange={(e) => setForm({ ...form, companyName: e.target.value })} maxLength={160} />
              </Field>
              <Field label="Your job title" htmlFor="r-title">
                <Input id="r-title" value={form.jobTitle ?? ''} onChange={(e) => setForm({ ...form, jobTitle: e.target.value })} maxLength={120} placeholder="Talent Acquisition Lead" />
              </Field>
              <Field label="Company website" htmlFor="r-website" className="sm:col-span-2" hint="Must start with http:// or https://">
                <Input id="r-website" value={form.companyWebsite ?? ''} onChange={(e) => setForm({ ...form, companyWebsite: e.target.value })} maxLength={255} placeholder="https://example.com" />
              </Field>
            </div>
            <div className="flex justify-end">
              <Button type="submit" loading={saving}>Save profile</Button>
            </div>
          </CardContent>
        </Card>
      </form>
    </div>
  )
}
