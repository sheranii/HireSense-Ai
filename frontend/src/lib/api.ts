const API_BASE = (import.meta.env.VITE_API_BASE_URL as string | undefined) || '/api/v1'

export interface UserMe {
  id: string
  email: string
  fullName: string
  roles: string[]
  enabled: boolean
  createdAt?: string
}

export interface AuthPayload {
  accessToken: string
  refreshToken: string
  tokenType: string
  expiresIn: number
  user: UserMe
}

export interface ApiEnvelope<T> {
  success: boolean
  message: string
  data: T
  timestamp: string
}

export interface PageResult<T> {
  content: T[]
  page: number
  size: number
  totalElements: number
  totalPages: number
  last: boolean
}

export class ApiError extends Error {
  status: number
  code?: string
  fields?: Record<string, string>

  constructor(message: string, status: number, code?: string, fields?: Record<string, string>) {
    super(message)
    this.status = status
    this.code = code
    this.fields = fields
  }
}

const ACCESS_KEY = 'hs_access_token'
const REFRESH_KEY = 'hs_refresh_token'
const USER_KEY = 'hs_user'

export const tokenStore = {
  access: () => localStorage.getItem(ACCESS_KEY),
  refresh: () => localStorage.getItem(REFRESH_KEY),
  user: (): UserMe | null => {
    try {
      const raw = localStorage.getItem(USER_KEY)
      return raw ? (JSON.parse(raw) as UserMe) : null
    } catch {
      return null
    }
  },
  set(payload: AuthPayload) {
    localStorage.setItem(ACCESS_KEY, payload.accessToken)
    localStorage.setItem(REFRESH_KEY, payload.refreshToken)
    localStorage.setItem(USER_KEY, JSON.stringify(payload.user))
  },
  setUser(user: UserMe) {
    localStorage.setItem(USER_KEY, JSON.stringify(user))
  },
  clear() {
    localStorage.removeItem(ACCESS_KEY)
    localStorage.removeItem(REFRESH_KEY)
    localStorage.removeItem(USER_KEY)
  },
}

let refreshInFlight: Promise<boolean> | null = null

async function tryRefresh(): Promise<boolean> {
  const refreshToken = tokenStore.refresh()
  if (!refreshToken) return false
  if (!refreshInFlight) {
    refreshInFlight = (async () => {
      try {
        const res = await fetch(`${API_BASE}/auth/refresh`, {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ refreshToken }),
        })
        if (!res.ok) {
          tokenStore.clear()
          window.dispatchEvent(new Event('hs:logout'))
          return false
        }
        const body = (await res.json()) as ApiEnvelope<AuthPayload>
        tokenStore.set(body.data)
        return true
      } catch {
        return false
      } finally {
        // Allow a later refresh attempt after this one settles.
        setTimeout(() => { refreshInFlight = null }, 0)
      }
    })()
  }
  return refreshInFlight
}

interface RequestOptions {
  method?: string
  body?: unknown
  auth?: boolean
  formData?: FormData
  signal?: AbortSignal
}

/** Dispatched with detail=true while a sleeping free-tier backend wakes up. */
export const SERVER_WAKING_EVENT = 'hs:server-waking'

const WAKE_MAX_RETRIES = 8
const WAKE_RETRY_DELAY_MS = 8000
const WAKE_STATUSES = new Set([502, 503, 504])

function setServerWaking(active: boolean) {
  if (typeof window !== 'undefined') {
    window.dispatchEvent(new CustomEvent<boolean>(SERVER_WAKING_EVENT, { detail: active }))
  }
}

function sleep(ms: number) {
  return new Promise((resolve) => setTimeout(resolve, ms))
}

async function raw<T>(path: string, options: RequestOptions = {}, retry = true, attempt = 0): Promise<T> {
  const method = options.method || 'GET'
  // Only safe, idempotent GET requests are retried while the host spins up.
  const canWakeRetry = method === 'GET' && attempt < WAKE_MAX_RETRIES && !options.signal?.aborted
  const wakeAndRetry = async (): Promise<T> => {
    setServerWaking(true)
    await sleep(WAKE_RETRY_DELAY_MS)
    if (options.signal?.aborted) {
      setServerWaking(false)
      throw new ApiError('Request cancelled.', 0, 'ABORTED')
    }
    return raw<T>(path, options, retry, attempt + 1)
  }

  const headers: Record<string, string> = { Accept: 'application/json' }
  if (!options.formData && options.body !== undefined) headers['Content-Type'] = 'application/json'
  if (options.auth !== false) {
    const token = tokenStore.access()
    if (token) headers.Authorization = `Bearer ${token}`
  }
  let res: Response
  try {
    res = await fetch(`${API_BASE}${path}`, {
      method,
      headers,
      body: options.formData ? options.formData : options.body !== undefined ? JSON.stringify(options.body) : undefined,
      signal: options.signal,
    })
  } catch {
    if (canWakeRetry) return wakeAndRetry()
    setServerWaking(false)
    throw new ApiError('Cannot reach the server. Check your connection and try again.', 0, 'NETWORK_ERROR')
  }

  if (WAKE_STATUSES.has(res.status) && canWakeRetry) return wakeAndRetry()
  setServerWaking(false)

  if (res.status === 401 && retry && options.auth !== false && tokenStore.refresh()) {
    const refreshed = await tryRefresh()
    if (refreshed) return raw<T>(path, options, false)
  }

  if (res.status === 204) return undefined as T

  let envelope: ApiEnvelope<T> | { message?: string; detail?: string } | null = null
  let parsed = true
  try {
    envelope = await res.json()
  } catch {
    // non-JSON body (for example a proxy error page)
    parsed = false
  }

  if (!res.ok) {
    const env = envelope as { message?: string; data?: { code?: string; fields?: Record<string, string> }; detail?: string } | null
    const message = env?.message || env?.detail || `Request failed (${res.status})`
    throw new ApiError(message, res.status, env?.data?.code, env?.data?.fields)
  }

  // A 200 response without the API envelope means a proxy or loading page answered.
  if (!parsed || !envelope || typeof envelope !== 'object' || !('data' in envelope)) {
    if (canWakeRetry) return wakeAndRetry()
    throw new ApiError('The server returned an unexpected response. Try again in a moment.', res.status, 'BAD_RESPONSE')
  }
  return (envelope as ApiEnvelope<T>).data
}

export const api = {
  get: <T,>(path: string, options?: RequestOptions) => raw<T>(path, { ...options, method: 'GET' }),
  post: <T,>(path: string, body?: unknown, options?: RequestOptions) =>
    raw<T>(path, { ...options, method: 'POST', body }),
  put: <T,>(path: string, body?: unknown) => raw<T>(path, { method: 'PUT', body }),
  patch: <T,>(path: string, body?: unknown) => raw<T>(path, { method: 'PATCH', body }),
  delete: <T,>(path: string) => raw<T>(path, { method: 'DELETE' }),
  upload: <T,>(path: string, formData: FormData) => raw<T>(path, { method: 'POST', formData }),
  base: API_BASE,
}

export function errorMessage(err: unknown): string {
  if (err instanceof ApiError) return err.message
  if (err instanceof Error) return err.message
  return 'Something went wrong'
}
