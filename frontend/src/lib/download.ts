import { api, tokenStore, ApiError } from '@/lib/api'

export async function downloadWithAuth(path: string, fileName: string) {
  const token = tokenStore.access()
  const res = await fetch(`${api.base}${path}`, {
    headers: token ? { Authorization: `Bearer ${token}` } : {},
  })
  if (!res.ok) throw new ApiError('Download failed', res.status)
  const blob = await res.blob()
  const url = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url
  a.download = fileName
  document.body.appendChild(a)
  a.click()
  a.remove()
  URL.revokeObjectURL(url)
}
