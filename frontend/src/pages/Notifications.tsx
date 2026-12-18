import * as React from 'react'
import { useNavigate } from 'react-router-dom'
import { Bell, CheckCheck } from 'lucide-react'
import { api, errorMessage, type PageResult } from '@/lib/api'
import { relativeTime, cn } from '@/lib/utils'
import { PageHeader, PageSkeleton } from '@/components/shared'
import { EmptyState } from '@/components/ui/feedback'
import { Button } from '@/components/ui/button'
import { useToast } from '@/components/ui/toast'

interface NotificationItem {
  id: string
  title: string
  message: string
  type: string
  link?: string | null
  read: boolean
  createdAt: string
}

export default function NotificationsPage() {
  const [items, setItems] = React.useState<NotificationItem[]>([])
  const [loading, setLoading] = React.useState(true)
  const [page, setPage] = React.useState(0)
  const [totalPages, setTotalPages] = React.useState(1)
  const [error, setError] = React.useState<string | null>(null)
  const navigate = useNavigate()
  const toast = useToast()

  const load = React.useCallback(async () => {
    setLoading(true)
    setError(null)
    try {
      const res = await api.get<PageResult<NotificationItem>>(`/notifications?page=${page}&size=20`)
      setItems(res.content)
      setTotalPages(Math.max(1, res.totalPages))
    } catch (err) {
      setError(errorMessage(err))
    } finally {
      setLoading(false)
    }
  }, [page])

  React.useEffect(() => { void load() }, [load])

  async function open(n: NotificationItem) {
    if (!n.read) {
      try { await api.post(`/notifications/${n.id}/read`) } catch { /* ignore */ }
    }
    if (n.link) navigate(n.link)
    else void load()
  }

  async function markAll() {
    try {
      await api.post('/notifications/read-all')
      toast.success('All notifications marked as read')
      void load()
    } catch (err) {
      toast.error('Could not update notifications', errorMessage(err))
    }
  }

  return (
    <div>
      <PageHeader
        title="Notifications"
        description="Updates about applications, interviews and account activity."
        actions={<Button variant="outline" size="sm" onClick={markAll}><CheckCheck /> Mark all read</Button>}
      />
      {loading ? <PageSkeleton /> : error ? (
        <EmptyState icon={<Bell className="h-4 w-4" />} title="Could not load notifications" description={error} action={<Button variant="outline" onClick={() => void load()}>Retry</Button>} />
      ) : items.length === 0 ? (
        <EmptyState icon={<Bell className="h-4 w-4" />} title="No notifications yet" description="You will see updates here when something changes." />
      ) : (
        <div className="space-y-2">
          {items.map((n) => (
            <button
              key={n.id}
              onClick={() => void open(n)}
              className={cn('block w-full rounded-lg border bg-card p-4 text-left transition-colors hover:bg-secondary/30', !n.read && 'border-primary/40 bg-primary/5')}
            >
              <div className="flex items-start gap-3">
                {!n.read && <span className="mt-1.5 h-2 w-2 shrink-0 rounded-full bg-primary" />}
                <div className="min-w-0 flex-1">
                  <div className="flex flex-wrap items-center gap-2">
                    <p className="text-sm font-medium">{n.title}</p>
                    <span className="text-[11px] text-muted-foreground">{relativeTime(n.createdAt)}</span>
                  </div>
                  <p className="mt-0.5 text-sm text-muted-foreground break-words">{n.message}</p>
                </div>
              </div>
            </button>
          ))}
          {totalPages > 1 && (
            <div className="flex items-center justify-between pt-2 text-sm text-muted-foreground">
              <Button variant="outline" size="sm" disabled={page === 0} onClick={() => setPage((p) => p - 1)}>Previous</Button>
              <span>Page {page + 1} of {totalPages}</span>
              <Button variant="outline" size="sm" disabled={page + 1 >= totalPages} onClick={() => setPage((p) => p + 1)}>Next</Button>
            </div>
          )}
        </div>
      )}
    </div>
  )
}
