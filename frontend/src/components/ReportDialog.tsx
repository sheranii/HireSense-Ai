import * as React from 'react'
import { api, errorMessage } from '@/lib/api'
import { Button } from '@/components/ui/button'
import { Dialog } from '@/components/ui/feedback'
import { Field, Select, Textarea } from '@/components/ui/form'
import { useToast } from '@/components/ui/toast'

export function ReportDialog({ open, onClose, jobId, applicationId }: {
  open: boolean
  onClose: () => void
  jobId?: string
  applicationId?: string
}) {
  const toast = useToast()
  const [reason, setReason] = React.useState('Misleading job information')
  const [details, setDetails] = React.useState('')
  const [busy, setBusy] = React.useState(false)

  async function submit() {
    setBusy(true)
    try {
      await api.post('/reports', { jobId: jobId ?? null, applicationId: applicationId ?? null, reason, details: details.trim() || null })
      toast.success('Report submitted', 'An administrator will review it.')
      setDetails('')
      onClose()
    } catch (err) {
      toast.error('Could not submit report', errorMessage(err))
    } finally {
      setBusy(false)
    }
  }

  return (
    <Dialog
      open={open}
      onClose={onClose}
      title="Report a problem"
      description="Reports go to platform administrators for review. False reports may be ignored."
      footer={
        <>
          <Button variant="outline" onClick={onClose}>Cancel</Button>
          <Button loading={busy} onClick={() => void submit()}>Submit report</Button>
        </>
      }
    >
      <div className="space-y-4">
        <Field label="Reason" htmlFor="report-reason">
          <Select id="report-reason" value={reason} onChange={(e) => setReason(e.target.value)}>
            <option>Misleading job information</option>
            <option>Discriminatory or offensive content</option>
            <option>Spam or scam</option>
            <option>Fake application or profile</option>
            <option>Other</option>
          </Select>
        </Field>
        <Field label="Details (optional)" htmlFor="report-details">
          <Textarea id="report-details" maxLength={2000} value={details} onChange={(e) => setDetails(e.target.value)} placeholder="Describe the problem briefly." />
        </Field>
      </div>
    </Dialog>
  )
}
