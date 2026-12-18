import * as React from 'react'
import { Search, ShieldCheck, UserCog, Users as UsersIcon } from 'lucide-react'
import { api, errorMessage, type PageResult } from '@/lib/api'
import { formatDate, initials } from '@/lib/utils'
import { useAuth } from '@/context/AuthContext'
import { Button } from '@/components/ui/button'
import { Badge } from '@/components/ui/badge'
import { Dialog, EmptyState, Skeleton } from '@/components/ui/feedback'
import { Field, Input, Select } from '@/components/ui/form'
import { useToast } from '@/components/ui/toast'
import { PageHeader } from '@/components/shared'

interface AdminUser {
  id: string
  email: string
  fullName: string
  enabled: boolean
  roles: string[]
  createdAt: string
}

const ALL_ROLES = ['CANDIDATE', 'RECRUITER', 'ADMIN']

export default function AdminUsers() {
  const { user: me, refreshUser } = useAuth()
  const toast = useToast()
  const [draft, setDraft] = React.useState({ role: '', q: '' })
  const [filters, setFilters] = React.useState({ role: '', q: '' })
  const [page, setPage] = React.useState(0)
  const [data, setData] = React.useState<PageResult<AdminUser> | null>(null)
  const [loading, setLoading] = React.useState(true)
  const [error, setError] = React.useState<string | null>(null)
  const [busyId, setBusyId] = React.useState<string | null>(null)
  const [roleTarget, setRoleTarget] = React.useState<AdminUser | null>(null)
  const [roleDraft, setRoleDraft] = React.useState<string[]>([])
  const [savingRoles, setSavingRoles] = React.useState(false)

  const load = React.useCallback(async () => {
    setLoading(true)
    setError(null)
    const params = new URLSearchParams({ page: String(page), size: '20' })
    if (filters.role) params.set('role', filters.role)
    if (filters.q.trim()) params.set('q', filters.q.trim())
    try {
      setData(await api.get<PageResult<AdminUser>>(`/admin/users?${params.toString()}`))
    } catch (err) {
      setError(errorMessage(err))
    } finally {
      setLoading(false)
    }
  }, [filters, page])

  React.useEffect(() => { void load() }, [load])

  function applyFilters(e: React.FormEvent) {
    e.preventDefault()
    setPage(0)
    setFilters({ ...draft })
  }

  function reset() {
    setDraft({ role: '', q: '' })
    setFilters({ role: '', q: '' })
    setPage(0)
  }

  async function toggleEnabled(u: AdminUser) {
    setBusyId(u.id)
    try {
      await api.patch(`/admin/users/${u.id}/status`, { enabled: !u.enabled })
      toast.success(u.enabled ? 'Account disabled' : 'Account enabled', u.enabled ? 'The user can no longer sign in.' : 'The user can sign in again.')
      await load()
    } catch (err) {
      toast.error('Could not update account', errorMessage(err))
    } finally {
      setBusyId(null)
    }
  }

  function openRoles(u: AdminUser) {
    setRoleTarget(u)
    setRoleDraft([...u.roles])
  }

  async function saveRoles() {
    if (!roleTarget) return
    if (roleDraft.length === 0) { toast.error('Choose at least one role'); return }
    setSavingRoles(true)
    try {
      await api.patch(`/admin/users/${roleTarget.id}/roles`, { roles: roleDraft })
      toast.success('Roles updated', 'The user must sign in again for the change to take effect.')
      setRoleTarget(null)
      if (roleTarget.id === me?.id) await refreshUser()
      await load()
    } catch (err) {
      toast.error('Could not update roles', errorMessage(err))
    } finally {
      setSavingRoles(false)
    }
  }

  return (
    <div>
      <PageHeader title="Users" description="Search accounts, enable or disable them, and manage roles. Changes are written to the audit log." />

      <form onSubmit={applyFilters} className="surface mb-5 grid gap-3 p-4 sm:grid-cols-2 lg:grid-cols-4">
        <Field label="Search" htmlFor="u-q">
          <Input id="u-q" value={draft.q} onChange={(e) => setDraft({ ...draft, q: e.target.value })} placeholder="Name or email" />
        </Field>
        <Field label="Role" htmlFor="u-role">
          <Select id="u-role" value={draft.role} onChange={(e) => setDraft({ ...draft, role: e.target.value })}>
            <option value="">All roles</option>
            {ALL_ROLES.map((r) => <option key={r} value={r}>{r.charAt(0) + r.slice(1).toLowerCase()}</option>)}
          </Select>
        </Field>
        <div className="flex items-end gap-2 sm:col-span-2">
          <Button type="button" variant="ghost" onClick={reset}>Reset</Button>
          <Button type="submit" className="flex-1"><Search /> Apply filters</Button>
        </div>
      </form>

      {loading ? (
        <div className="space-y-2">{[0, 1, 2, 3].map((i) => <Skeleton key={i} className="h-16" />)}</div>
      ) : error ? (
        <EmptyState icon={<UsersIcon className="h-4 w-4" />} title="Could not load users" description={error} action={<Button variant="outline" onClick={() => void load()}>Retry</Button>} />
      ) : !data || data.content.length === 0 ? (
        <EmptyState icon={<UsersIcon className="h-4 w-4" />} title="No users found" description="Try a different search or role filter." action={<Button variant="outline" onClick={reset}>Clear filters</Button>} />
      ) : (
        <>
          <p className="mb-3 text-xs text-muted-foreground">{data.totalElements} {data.totalElements === 1 ? 'user' : 'users'}</p>
          <div className="space-y-2">
            {data.content.map((u) => {
              const isSelf = u.id === me?.id
              const isAdmin = u.roles.includes('ADMIN')
              return (
                <div key={u.id} className="surface flex flex-col gap-3 p-4 sm:flex-row sm:items-center sm:justify-between">
                  <div className="flex min-w-0 items-center gap-3">
                    <span className="flex h-9 w-9 shrink-0 items-center justify-center rounded-full bg-secondary text-xs font-semibold">{initials(u.fullName)}</span>
                    <div className="min-w-0">
                      <div className="flex flex-wrap items-center gap-1.5">
                        <p className="truncate text-sm font-medium">{u.fullName}</p>
                        {isSelf && <Badge variant="muted">You</Badge>}
                        <Badge variant={u.enabled ? 'success' : 'destructive'}>{u.enabled ? 'Active' : 'Disabled'}</Badge>
                      </div>
                      <p className="truncate text-xs text-muted-foreground">{u.email} · Joined {formatDate(u.createdAt)}</p>
                      <div className="mt-1 flex flex-wrap gap-1">
                        {u.roles.map((r) => (
                          <Badge key={r} variant={r === 'ADMIN' ? 'accent' : r === 'RECRUITER' ? 'default' : 'secondary'}>{r.charAt(0) + r.slice(1).toLowerCase()}</Badge>
                        ))}
                      </div>
                    </div>
                  </div>
                  <div className="flex shrink-0 flex-wrap gap-2">
                    <Button size="sm" variant="outline" onClick={() => openRoles(u)}><UserCog /> Roles</Button>
                    <Button
                      size="sm"
                      variant={u.enabled ? 'ghost' : 'outline'}
                      className={u.enabled ? 'text-destructive hover:bg-destructive/10 hover:text-destructive' : undefined}
                      loading={busyId === u.id}
                      disabled={isSelf || isAdmin}
                      title={isAdmin ? 'Administrator accounts cannot be disabled through the API' : isSelf ? 'You cannot disable your own account' : undefined}
                      onClick={() => void toggleEnabled(u)}
                    >
                      <ShieldCheck /> {u.enabled ? 'Disable' : 'Enable'}
                    </Button>
                  </div>
                </div>
              )
            })}
          </div>
          {data.totalPages > 1 && (
            <div className="mt-5 flex items-center justify-between text-sm text-muted-foreground">
              <Button variant="outline" size="sm" disabled={page === 0} onClick={() => setPage((p) => p - 1)}>Previous</Button>
              <span>Page {data.page + 1} of {data.totalPages}</span>
              <Button variant="outline" size="sm" disabled={data.last} onClick={() => setPage((p) => p + 1)}>Next</Button>
            </div>
          )}
        </>
      )}

      <Dialog
        open={!!roleTarget}
        onClose={() => setRoleTarget(null)}
        title="Manage roles"
        description={roleTarget ? `${roleTarget.fullName} (${roleTarget.email}). The user is signed out and must sign in again after a role change.` : undefined}
        footer={
          <>
            <Button variant="outline" onClick={() => setRoleTarget(null)}>Cancel</Button>
            <Button loading={savingRoles} onClick={() => void saveRoles()}>Save roles</Button>
          </>
        }
      >
        <div className="space-y-2.5">
          {ALL_ROLES.map((r) => {
            const checked = roleDraft.includes(r)
            const locked = roleTarget?.roles.includes('ADMIN') && r === 'ADMIN'
            return (
              <label key={r} className="flex items-center gap-3 rounded-lg border p-3 text-sm">
                <input
                  type="checkbox"
                  checked={checked}
                  disabled={locked}
                  onChange={(e) => setRoleDraft((prev) => e.target.checked ? [...prev, r] : prev.filter((x) => x !== r))}
                  className="h-4 w-4 accent-[hsl(var(--primary))]"
                />
                <span className="font-medium">{r.charAt(0) + r.slice(1).toLowerCase()}</span>
                <span className="ml-auto text-xs text-muted-foreground">
                  {r === 'CANDIDATE' ? 'Upload resumes and apply' : r === 'RECRUITER' ? 'Post jobs and review applicants' : 'Administer the platform'}
                </span>
              </label>
            )
          })}
          {roleTarget?.roles.includes('ADMIN') && (
            <p className="text-xs text-muted-foreground">The administrator role cannot be removed through the API.</p>
          )}
        </div>
      </Dialog>
    </div>
  )
}
