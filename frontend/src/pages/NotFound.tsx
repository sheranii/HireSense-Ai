import { Link } from 'react-router-dom'
import { Button } from '@/components/ui/button'
import { useAuth } from '@/context/AuthContext'

export default function NotFound() {
  const { user, homeFor } = useAuth()
  return (
    <div className="flex min-h-screen flex-col items-center justify-center gap-4 px-4 text-center">
      <p className="font-mono text-sm text-primary">404</p>
      <h1 className="text-2xl font-semibold tracking-tight">Page not found</h1>
      <p className="max-w-sm text-sm text-muted-foreground">The page you requested does not exist or you do not have access to it.</p>
      <Link to={user ? homeFor() : '/'}><Button>Go to {user ? 'dashboard' : 'home'}</Button></Link>
    </div>
  )
}
