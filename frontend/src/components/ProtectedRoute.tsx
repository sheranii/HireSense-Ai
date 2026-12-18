import * as React from 'react'
import { Navigate, Outlet } from 'react-router-dom'
import { useAuth } from '@/context/AuthContext'
import { PageSkeleton } from '@/components/shared'

export function ProtectedRoute({ role, children }: { role?: string; children?: React.ReactNode }) {
  const { user, ready } = useAuth()
  if (!ready) {
    return (
      <div className="mx-auto max-w-5xl p-6">
        <PageSkeleton />
      </div>
    )
  }
  if (!user) return <Navigate to="/login" replace />
  if (role && !user.roles.includes(role)) {
    const home = user.roles.includes('ADMIN') ? '/admin' : user.roles.includes('RECRUITER') ? '/recruiter' : '/candidate'
    return <Navigate to={home} replace />
  }
  return <>{children ?? <Outlet />}</>
}
