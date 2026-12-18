import * as React from 'react'
import { Link } from 'react-router-dom'
import { FileText, Star, Trash2, Upload } from 'lucide-react'
import { api, errorMessage } from '@/lib/api'
import { formatBytes, formatDate } from '@/lib/utils'
import type { Resume } from '@/lib/types'
import { useToast } from '@/components/ui/toast'
import { Button } from '@/components/ui/button'
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card'
import { Dialog, EmptyState, Skeleton } from '@/components/ui/feedback'
import { Badge } from '@/components/ui/badge'
import { MatchScoreBadge, PageHeader } from '@/components/shared'

export default function Resumes() {
  const [resumes, setResumes] = React.useState<Resume[]>([])
  const [loading, setLoading] = React.useState(true)
  const [error, setError] = React.useState<string | null>(null)
  const [file, setFile] = React.useState<File | null>(null)
  const [consent, setConsent] = React.useState(false)
  const [uploading, setUploading] = React.useState(false)
  const [busyId, setBusyId] = React.useState<string | null>(null)
  const [deleteTarget, setDeleteTarget] = React.useState<Resume | null>(null)
  const [deleting, setDeleting] = React.useState(false)
  const fileRef = React.useRef<HTMLInputElement>(null)
  const toast = useToast()

  const load = React.useCallback(async () => {
    setLoading(true)
    setError(null)
    try {
      setResumes(await api.get<Resume[]>('/resumes'))
    } catch (err) {
      setError(errorMessage(err))
    } finally {
      setLoading(false)
    }
  }, [])

  React.useEffect(() => { void load() }, [load])

  async function upload(e: React.FormEvent) {
    e.preventDefault()
    if (!file) { toast.error('Choose a file', 'Select a PDF or DOCX resume first.'); return }
    if (!consent) { toast.error('Consent required', 'Tick the consent box before uploading.'); return }
    const fd = new FormData()
    fd.append('file', file)
    fd.append('consent', 'true')
    setUploading(true)
    try {
      await api.upload('/resumes', fd)
      toast.success('Resume uploaded', 'Text was extracted and the resume was analyzed.')
      setFile(null)
      setConsent(false)
      if (fileRef.current) fileRef.current.value = ''
      await load()
    } catch (err) {
      toast.error('Upload failed', errorMessage(err))
    } finally {
      setUploading(false)
    }
  }

  async function setPrimary(r: Resume) {
    setBusyId(r.id)
    try {
      await api.post(`/resumes/${r.id}/primary`)
      toast.success('Primary resume updated')
      await load()
    } catch (err) {
      toast.error('Could not update primary resume', errorMessage(err))
    } finally {
      setBusyId(null)
    }
  }

  async function analyze(r: Resume) {
    setBusyId(r.id)
    try {
      const result = await api.post<{ atsScore?: number }>(`/resumes/${r.id}/analyze`)
      toast.success('Analysis complete', result?.atsScore != null ? `ATS score: ${result.atsScore}/100` : undefined)
      await load()
    } catch (err) {
      toast.error('Analysis failed', errorMessage(err))
    } finally {
      setBusyId(null)
    }
  }

  async function confirmDelete() {
    if (!deleteTarget) return
    setDeleting(true)
    try {
      await api.delete(`/resumes/${deleteTarget.id}`)
      toast.success('Resume deleted', 'The file, its text and its analyses were removed.')
      setDeleteTarget(null)
      await load()
    } catch (err) {
      toast.error('Delete failed', errorMessage(err))
    } finally {
      setDeleting(false)
    }
  }

  return (
    <div>
      <PageHeader
        title="Resumes"
        description="Upload PDF or DOCX resumes, choose a primary resume for matching and run ATS compatibility analysis."
      />

      <Card className="mb-6">
        <CardHeader><CardTitle>Upload a resume</CardTitle></CardHeader>
        <CardContent>
          <form onSubmit={upload} className="space-y-4">
            <div className="flex flex-col gap-3 sm:flex-row sm:items-center">
              <input
                ref={fileRef}
                type="file"
                accept=".pdf,.docx,application/pdf,application/vnd.openxmlformats-officedocument.wordprocessingml.document"
                onChange={(e) => setFile(e.target.files?.[0] ?? null)}
                className="block w-full text-sm text-muted-foreground file:mr-3 file:rounded-md file:border-0 file:bg-secondary file:px-3 file:py-2 file:text-sm file:font-medium file:text-secondary-foreground hover:file:bg-secondary/80"
                aria-label="Resume file"
              />
              <Button type="submit" loading={uploading} disabled={!file || !consent}><Upload /> Upload</Button>
            </div>
            <label className="flex items-start gap-2.5 text-sm">
              <input type="checkbox" checked={consent} onChange={(e) => setConsent(e.target.checked)} className="mt-0.5 h-4 w-4 accent-[hsl(var(--primary))]" />
              <span className="text-muted-foreground">
                I consent to HireSense extracting text from this resume and using it to analyze my resume and compute job match scores.
                I can delete the resume and its data at any time. PDF or DOCX, up to 5 MB.
              </span>
            </label>
          </form>
        </CardContent>
      </Card>

      {loading ? (
        <div className="space-y-2">{[0, 1].map((i) => <Skeleton key={i} className="h-24" />)}</div>
      ) : error ? (
        <EmptyState icon={<FileText className="h-4 w-4" />} title="Could not load resumes" description={error} action={<Button variant="outline" onClick={() => void load()}>Retry</Button>} />
      ) : resumes.length === 0 ? (
        <EmptyState icon={<FileText className="h-4 w-4" />} title="No resumes yet" description="Upload your first resume above. You can keep several versions and pick one as primary." />
      ) : (
        <div className="space-y-3">
          {resumes.map((r) => (
            <div key={r.id} className="surface flex flex-col gap-3 p-4 sm:flex-row sm:items-center sm:justify-between">
              <div className="flex min-w-0 items-start gap-3">
                <span className="flex h-10 w-10 shrink-0 items-center justify-center rounded-md bg-secondary text-muted-foreground"><FileText className="h-4 w-4" /></span>
                <div className="min-w-0">
                  <div className="flex flex-wrap items-center gap-2">
                    <Link to={`/candidate/resumes/${r.id}`} className="truncate text-sm font-medium hover:text-primary hover:underline">{r.fileName}</Link>
                    {r.isPrimary && <Badge variant="accent">Primary</Badge>}
                    <MatchScoreBadge score={r.latestScore} showLabel={false} />
                  </div>
                  <p className="mt-0.5 text-xs text-muted-foreground">
                    {formatBytes(r.fileSize)} · Uploaded {formatDate(r.createdAt)}
                    {r.latestScore == null && ' · Not analyzed yet'}
                  </p>
                </div>
              </div>
              <div className="flex flex-wrap items-center gap-2">
                <Link to={`/candidate/resumes/${r.id}`}><Button size="sm" variant="outline">View analysis</Button></Link>
                <Button size="sm" variant="outline" loading={busyId === r.id} onClick={() => void analyze(r)}>Analyze</Button>
                {!r.isPrimary && (
                  <Button size="sm" variant="ghost" loading={busyId === r.id} onClick={() => void setPrimary(r)}><Star /> Set primary</Button>
                )}
                <Button size="sm" variant="ghost" className="text-destructive hover:bg-destructive/10 hover:text-destructive" onClick={() => setDeleteTarget(r)} aria-label={`Delete ${r.fileName}`}>
                  <Trash2 />
                </Button>
              </div>
            </div>
          ))}
        </div>
      )}

      <Dialog
        open={!!deleteTarget}
        onClose={() => setDeleteTarget(null)}
        title="Delete this resume?"
        description={deleteTarget ? `${deleteTarget.fileName} and its analysis data will be removed permanently. Applications that used it will no longer show the resume text.` : undefined}
        footer={
          <>
            <Button variant="outline" onClick={() => setDeleteTarget(null)}>Cancel</Button>
            <Button variant="destructive" loading={deleting} onClick={() => void confirmDelete()}>Delete resume</Button>
          </>
        }
      />
    </div>
  )
}
