import axios, { AxiosError } from 'axios'

const TOKEN_KEY = 'sth.token'
const SESSION_KEY = 'sth.session'

function safeGet(key: string): string | null {
  try { return localStorage.getItem(key) } catch { return null }
}
function safeSet(key: string, value: string | null) {
  try { if (value === null) localStorage.removeItem(key); else localStorage.setItem(key, value) } catch { /* stockage indisponible */ }
}

export const tokenStore = {
  get: () => safeGet(TOKEN_KEY),
  set: (t: string | null) => safeSet(TOKEN_KEY, t),
}

/** Identifiant de session anonyme (pseudonyme, sans donnée personnelle) pour relier les événements d'un visiteur. */
export function sessionId(): string {
  let id = safeGet(SESSION_KEY)
  if (!id) {
    id = crypto.randomUUID()
    safeSet(SESSION_KEY, id)
  }
  return id
}

export const api = axios.create({ baseURL: import.meta.env.VITE_API_URL ?? '/api', timeout: 20_000 })

api.interceptors.request.use((config) => {
  const t = tokenStore.get()
  if (t) config.headers.Authorization = `Bearer ${t}`
  config.headers['X-Session-Id'] = sessionId()
  return config
})

api.interceptors.response.use(
  (r) => r,
  (err: AxiosError) => {
    if (err.response?.status === 401 && tokenStore.get()) {
      tokenStore.set(null)
      window.dispatchEvent(new Event('sth:logout'))
    }
    return Promise.reject(err)
  },
)

export function errorMessage(e: unknown): string {
  if (axios.isAxiosError(e)) {
    const data = e.response?.data as { message?: string; details?: Record<string, string> } | undefined
    if (data?.details) return `${data.message ?? 'Erreur'} : ${Object.entries(data.details).map(([k, v]) => `${k} ${v}`).join(', ')}`
    return data?.message ?? e.message
  }
  return String(e)
}
