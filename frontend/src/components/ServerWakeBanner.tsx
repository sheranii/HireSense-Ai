import { useEffect, useState } from 'react'
import { Loader2 } from 'lucide-react'
import { SERVER_WAKING_EVENT } from '@/lib/api'

/**
 * Free hosting spins the backend down after 15 minutes without traffic.
 * The API client retries GET requests while the service wakes up and
 * dispatches SERVER_WAKING_EVENT so the user sees why the page is slow.
 */
export function ServerWakeBanner() {
  const [waking, setWaking] = useState(false)

  useEffect(() => {
    const onWaking = (event: Event) => setWaking(Boolean((event as CustomEvent<boolean>).detail))
    window.addEventListener(SERVER_WAKING_EVENT, onWaking)
    return () => window.removeEventListener(SERVER_WAKING_EVENT, onWaking)
  }, [])

  if (!waking) return null

  return (
    <div
      role="status"
      className="fixed inset-x-0 top-0 z-[100] flex items-center justify-center gap-2 bg-amber-500 px-4 py-2 text-center text-sm font-medium text-slate-950 shadow-md"
    >
      <Loader2 className="h-4 w-4 animate-spin" />
      The free demo server is waking up. This can take up to a minute.
    </div>
  )
}
