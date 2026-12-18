import * as React from 'react'
import { CheckCircle2, Info, X, XCircle } from 'lucide-react'
import { cn } from '@/lib/utils'

type ToastKind = 'success' | 'error' | 'info'
interface ToastItem { id: number; kind: ToastKind; title: string; description?: string }

interface ToastApi {
  success: (title: string, description?: string) => void
  error: (title: string, description?: string) => void
  info: (title: string, description?: string) => void
}

const ToastContext = React.createContext<ToastApi | null>(null)

export function useToast(): ToastApi {
  const ctx = React.useContext(ToastContext)
  if (!ctx) throw new Error('useToast must be used inside ToastProvider')
  return ctx
}

export function ToastProvider({ children }: { children: React.ReactNode }) {
  const [items, setItems] = React.useState<ToastItem[]>([])
  const idRef = React.useRef(0)

  const push = React.useCallback((kind: ToastKind, title: string, description?: string) => {
    const id = ++idRef.current
    setItems((prev) => [...prev.slice(-3), { id, kind, title, description }])
    window.setTimeout(() => setItems((prev) => prev.filter((t) => t.id !== id)), 5200)
  }, [])

  const api = React.useMemo<ToastApi>(() => ({
    success: (t, d) => push('success', t, d),
    error: (t, d) => push('error', t, d),
    info: (t, d) => push('info', t, d),
  }), [push])

  return (
    <ToastContext.Provider value={api}>
      {children}
      <div className="pointer-events-none fixed bottom-4 right-4 z-[60] flex w-full max-w-sm flex-col gap-2" aria-live="polite">
        {items.map((t) => (
          <div
            key={t.id}
            className="pointer-events-auto flex items-start gap-3 rounded-lg border bg-card p-3.5 shadow-lg animate-fade-up"
            role={t.kind === 'error' ? 'alert' : 'status'}
          >
            <span className={cn('mt-0.5', t.kind === 'success' && 'text-success', t.kind === 'error' && 'text-destructive', t.kind === 'info' && 'text-primary')}>
              {t.kind === 'success' ? <CheckCircle2 className="h-4 w-4" /> : t.kind === 'error' ? <XCircle className="h-4 w-4" /> : <Info className="h-4 w-4" />}
            </span>
            <div className="min-w-0 flex-1">
              <p className="text-sm font-medium">{t.title}</p>
              {t.description && <p className="mt-0.5 text-xs text-muted-foreground break-words">{t.description}</p>}
            </div>
            <button
              className="rounded p-0.5 text-muted-foreground hover:text-foreground"
              onClick={() => setItems((prev) => prev.filter((x) => x.id !== t.id))}
              aria-label="Dismiss notification"
            >
              <X className="h-3.5 w-3.5" />
            </button>
          </div>
        ))}
      </div>
    </ToastContext.Provider>
  )
}
