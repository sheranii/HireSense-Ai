import * as React from 'react'
import { Link, NavLink, Outlet, useLocation, useNavigate } from 'react-router-dom'
import {
  Bell, Briefcase, ClipboardList, FileText, GraduationCap, LayoutDashboard,
  LogOut, Menu, Moon, Shield, Sparkles, Sun, User, Users, X, Activity, Flag,
} from 'lucide-react'
import { useAuth } from '@/context/AuthContext'
import { useTheme } from '@/context/ThemeContext'
import { api } from '@/lib/api'
import { cn, initials, relativeTime } from '@/lib/utils'
import { Button } from '@/components/ui/button'
import type { PageResult } from '@/lib/api'

interface NavItem { to: string; label: string; icon: React.ReactNode; end?: boolean; role: string }

const NAV: NavItem[] = [
  { to: '/candidate', label: 'Dashboard', icon: <LayoutDashboard className="h-4 w-4" />, end: true, role: 'CANDIDATE' },
  { to: '/candidate/resumes', label: 'Resumes', icon: <FileText className="h-4 w-4" />, role: 'CANDIDATE' },
  { to: '/candidate/jobs', label: 'Find jobs', icon: <Briefcase className="h-4 w-4" />, role: 'CANDIDATE' },
  { to: '/candidate/applications', label: 'Applications', icon: <ClipboardList className="h-4 w-4" />, role: 'CANDIDATE' },
  { to: '/candidate/interview-prep', label: 'Interview prep', icon: <GraduationCap className="h-4 w-4" />, role: 'CANDIDATE' },
  { to: '/candidate/profile', label: 'Profile', icon: <User className="h-4 w-4" />, role: 'CANDIDATE' },

  { to: '/recruiter', label: 'Dashboard', icon: <LayoutDashboard className="h-4 w-4" />, end: true, role: 'RECRUITER' },
  { to: '/recruiter/jobs', label: 'My jobs', icon: <Briefcase className="h-4 w-4" />, role: 'RECRUITER' },
  { to: '/recruiter/interviews', label: 'Interviews', icon: <ClipboardList className="h-4 w-4" />, role: 'RECRUITER' },
  { to: '/recruiter/profile', label: 'Profile', icon: <User className="h-4 w-4" />, role: 'RECRUITER' },

  { to: '/admin', label: 'Overview', icon: <Activity className="h-4 w-4" />, end: true, role: 'ADMIN' },
  { to: '/admin/users', label: 'Users', icon: <Users className="h-4 w-4" />, role: 'ADMIN' },
  { to: '/admin/reports', label: 'Reports', icon: <Flag className="h-4 w-4" />, role: 'ADMIN' },
  { to: '/admin/audit-logs', label: 'Audit logs', icon: <Shield className="h-4 w-4" />, role: 'ADMIN' },
]

interface NotificationItem {
  id: string
  title: string
  message: string
  type: string
  link?: string | null
  read: boolean
  createdAt: string
}

function NotificationBell({ onNavigate }: { onNavigate?: () => void }) {
  const [open, setOpen] = React.useState(false)
  const [items, setItems] = React.useState<NotificationItem[]>([])
  const [unread, setUnread] = React.useState(0)
  const [loading, setLoading] = React.useState(false)
  const navigate = useNavigate()
  const ref = React.useRef<HTMLDivElement>(null)

  const loadCount = React.useCallback(() => {
    api.get<{ count: number }>('/notifications/unread-count')
      .then((r) => setUnread(r.count ?? 0))
      .catch(() => undefined)
  }, [])

  React.useEffect(() => {
    loadCount()
    const t = window.setInterval(loadCount, 60_000)
    return () => window.clearInterval(t)
  }, [loadCount])

  React.useEffect(() => {
    if (!open) return
    const onDoc = (e: MouseEvent) => {
      if (ref.current && !ref.current.contains(e.target as Node)) setOpen(false)
    }
    document.addEventListener('mousedown', onDoc)
    return () => document.removeEventListener('mousedown', onDoc)
  }, [open])

  async function toggle() {
    const next = !open
    setOpen(next)
    if (next) {
      setLoading(true)
      try {
        const page = await api.get<PageResult<NotificationItem>>('/notifications?page=0&size=10')
        setItems(page.content)
        loadCount()
      } catch {
        setItems([])
      } finally {
        setLoading(false)
      }
    }
  }

  async function openItem(n: NotificationItem) {
    if (!n.read) {
      try {
        await api.post(`/notifications/${n.id}/read`)
        setItems((prev) => prev.map((x) => (x.id === n.id ? { ...x, read: true } : x)))
        setUnread((u) => Math.max(0, u - 1))
      } catch {
        // ignore
      }
    }
    setOpen(false)
    onNavigate?.()
    if (n.link) navigate(n.link)
  }

  async function markAll() {
    try {
      await api.post('/notifications/read-all')
      setItems((prev) => prev.map((x) => ({ ...x, read: true })))
      setUnread(0)
    } catch {
      // ignore
    }
  }

  return (
    <div className="relative" ref={ref}>
      <Button variant="ghost" size="icon" onClick={toggle} aria-label={`Notifications${unread ? `, ${unread} unread` : ''}`}>
        <Bell className="h-4 w-4" />
        {unread > 0 && (
          <span className="absolute -right-0.5 -top-0.5 flex h-4 min-w-4 items-center justify-center rounded-full bg-destructive px-1 text-[10px] font-semibold text-destructive-foreground">
            {unread > 9 ? '9+' : unread}
          </span>
        )}
      </Button>
      {open && (
        <div className="absolute right-0 z-50 mt-2 w-[min(22rem,calc(100vw-2rem))] overflow-hidden rounded-lg border bg-card shadow-xl animate-fade-up">
          <div className="flex items-center justify-between border-b px-4 py-3">
            <p className="text-sm font-semibold">Notifications</p>
            <button className="text-xs text-primary hover:underline disabled:opacity-50" onClick={markAll} disabled={unread === 0}>
              Mark all read
            </button>
          </div>
          <div className="max-h-80 overflow-y-auto scrollbar-thin">
            {loading && <p className="p-4 text-sm text-muted-foreground">Loading…</p>}
            {!loading && items.length === 0 && <p className="p-4 text-sm text-muted-foreground">No notifications yet.</p>}
            {!loading && items.map((n) => (
              <button
                key={n.id}
                onClick={() => openItem(n)}
                className={cn('block w-full border-b px-4 py-3 text-left transition-colors last:border-b-0 hover:bg-secondary/50', !n.read && 'bg-primary/5')}
              >
                <div className="flex items-start gap-2">
                  {!n.read && <span className="mt-1.5 h-1.5 w-1.5 shrink-0 rounded-full bg-primary" />}
                  <div className={cn('min-w-0 flex-1', n.read && 'pl-3.5')}>
                    <p className="text-sm font-medium">{n.title}</p>
                    <p className="mt-0.5 text-xs text-muted-foreground break-words">{n.message}</p>
                    <p className="mt-1 text-[11px] text-muted-foreground">{relativeTime(n.createdAt)}</p>
                  </div>
                </div>
              </button>
            ))}
          </div>
        </div>
      )}
    </div>
  )
}

function Brand() {
  return (
    <Link to="/" className="flex items-center gap-2.5">
      <span className="flex h-8 w-8 items-center justify-center rounded-lg bg-primary text-primary-foreground">
        <Sparkles className="h-4 w-4" />
      </span>
      <span className="text-base font-semibold tracking-tight">HireSense <span className="text-primary">AI</span></span>
    </Link>
  )
}

export function AppShell() {
  const { user, logout } = useAuth()
  const { theme, toggle } = useTheme()
  const location = useLocation()
  const navigate = useNavigate()
  const [mobileOpen, setMobileOpen] = React.useState(false)
  const [userMenu, setUserMenu] = React.useState(false)
  const menuRef = React.useRef<HTMLDivElement>(null)

  const primaryRole = user?.roles.includes('ADMIN') ? 'ADMIN' : user?.roles.includes('RECRUITER') ? 'RECRUITER' : 'CANDIDATE'
  const items = NAV.filter((n) => n.role === primaryRole)
  const base = primaryRole === 'ADMIN' ? '/admin' : primaryRole === 'RECRUITER' ? '/recruiter' : '/candidate'
  const roleLabel = primaryRole === 'ADMIN' ? 'Administrator' : primaryRole === 'RECRUITER' ? 'Recruiter' : 'Candidate'

  React.useEffect(() => { setMobileOpen(false) }, [location.pathname])

  React.useEffect(() => {
    if (!userMenu) return
    const onDoc = (e: MouseEvent) => {
      if (menuRef.current && !menuRef.current.contains(e.target as Node)) setUserMenu(false)
    }
    document.addEventListener('mousedown', onDoc)
    return () => document.removeEventListener('mousedown', onDoc)
  }, [userMenu])

  async function handleLogout() {
    await logout()
    navigate('/login', { replace: true })
  }

  function Sidebar() {
    return (
      <div className="flex h-full flex-col">
        <div className="flex h-16 items-center justify-between px-5">
          <Brand />
          <button className="rounded p-1 text-muted-foreground lg:hidden" onClick={() => setMobileOpen(false)} aria-label="Close menu">
            <X className="h-4 w-4" />
          </button>
        </div>
        <nav className="flex-1 space-y-1 px-3 py-3" aria-label="Main navigation">
          {items.map((item) => (
            <NavLink
              key={item.to}
              to={item.to}
              end={item.end}
              className={({ isActive }) => cn(
                'flex items-center gap-2.5 rounded-md px-3 py-2 text-sm font-medium transition-colors',
                isActive ? 'bg-primary/15 text-primary' : 'text-muted-foreground hover:bg-secondary/60 hover:text-foreground',
              )}
            >
              {item.icon}
              {item.label}
            </NavLink>
          ))}
        </nav>
        <div className="border-t p-4">
          <div className="flex items-center gap-3">
            <span className="flex h-8 w-8 items-center justify-center rounded-full bg-secondary text-xs font-semibold">
              {initials(user?.fullName)}
            </span>
            <div className="min-w-0 flex-1">
              <p className="truncate text-sm font-medium">{user?.fullName}</p>
              <p className="truncate text-[11px] text-muted-foreground">{roleLabel}</p>
            </div>
          </div>
        </div>
      </div>
    )
  }

  return (
    <div className="min-h-screen bg-background">
      {/* Mobile drawer */}
      {mobileOpen && (
        <div className="fixed inset-0 z-40 lg:hidden">
          <div className="absolute inset-0 bg-background/70 backdrop-blur-sm" onClick={() => setMobileOpen(false)} />
          <aside className="relative z-10 h-full w-64 border-r bg-card">
            <Sidebar />
          </aside>
        </div>
      )}

      {/* Desktop sidebar */}
      <aside className="fixed inset-y-0 left-0 z-30 hidden w-64 border-r bg-card lg:block">
        <Sidebar />
      </aside>

      <div className="lg:pl-64">
        <header className="sticky top-0 z-20 flex h-16 items-center gap-2 border-b bg-background/85 px-4 backdrop-blur sm:px-6">
          <Button variant="ghost" size="icon" className="lg:hidden" onClick={() => setMobileOpen(true)} aria-label="Open menu">
            <Menu className="h-4 w-4" />
          </Button>
          <div className="flex-1" />
          <NotificationBell />
          <Button variant="ghost" size="icon" onClick={toggle} aria-label={theme === 'dark' ? 'Switch to light theme' : 'Switch to dark theme'}>
            {theme === 'dark' ? <Sun className="h-4 w-4" /> : <Moon className="h-4 w-4" />}
          </Button>
          <div className="relative" ref={menuRef}>
            <button
              className="flex items-center gap-2 rounded-md px-1.5 py-1 hover:bg-secondary/60"
              onClick={() => setUserMenu((v) => !v)}
              aria-label="Account menu"
              aria-expanded={userMenu}
            >
              <span className="flex h-8 w-8 items-center justify-center rounded-full bg-secondary text-xs font-semibold">
                {initials(user?.fullName)}
              </span>
            </button>
            {userMenu && (
              <div className="absolute right-0 z-50 mt-2 w-56 overflow-hidden rounded-lg border bg-card shadow-xl animate-fade-up">
                <div className="border-b px-4 py-3">
                  <p className="truncate text-sm font-medium">{user?.fullName}</p>
                  <p className="truncate text-xs text-muted-foreground">{user?.email}</p>
                </div>
                <div className="p-1">
                  {primaryRole !== 'ADMIN' && (
                    <button
                      className="flex w-full items-center gap-2 rounded-md px-3 py-2 text-sm hover:bg-secondary/60"
                      onClick={() => { setUserMenu(false); navigate(`${base}/profile`) }}
                    >
                      <User className="h-4 w-4" /> Profile
                    </button>
                  )}
                  <button
                    className="flex w-full items-center gap-2 rounded-md px-3 py-2 text-sm text-destructive hover:bg-destructive/10"
                    onClick={handleLogout}
                  >
                    <LogOut className="h-4 w-4" /> Sign out
                  </button>
                </div>
              </div>
            )}
          </div>
        </header>
        <main className="mx-auto w-full max-w-6xl px-4 py-6 sm:px-6 lg:py-8">
          <Outlet />
        </main>
      </div>
    </div>
  )
}
