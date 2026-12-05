import { sessionId, tokenStore } from './client'

export type ClientEvent =
  | 'VIEW' | 'CLICK' | 'RECO_CLICK' | 'OUTBOUND_CLICK' | 'SHARE'
  | 'VIDEO_PLAY' | 'VIDEO_PAUSE' | 'VIDEO_SEEK' | 'VIDEO_PROGRESS' | 'VIDEO_COMPLETE' | 'VIDEO_RATE'
  | 'DOC_READ' | 'REPO_FILE_VIEW'

export interface TrackPayload {
  type: ClientEvent; resourceId?: number; slot?: string; requestId?: string; position?: number; dwellMs?: number
  value?: number; metadata?: string
  watchSessionId?: string; videoPosition?: number; videoDuration?: number; playbackRate?: number; seekFrom?: number
}

const BASE = import.meta.env.VITE_API_URL ?? '/api'

/**
 * Envoi « fire and forget » : le tracking ne bloque jamais l'interface.
 * `keepalive` permet d'envoyer le dernier événement même quand l'utilisateur quitte la page.
 */
export function track(p: TrackPayload): void {
  const headers: Record<string, string> = { 'Content-Type': 'application/json', 'X-Session-Id': sessionId() }
  const t = tokenStore.get()
  if (t) headers.Authorization = `Bearer ${t}`
  fetch(`${BASE}/events`, { method: 'POST', headers, body: JSON.stringify(p), keepalive: true }).catch(() => undefined)
}

/**
 * Ouvre une URL externe dans un nouvel onglet. Certains navigateurs intégrés (aperçu d'IDE, WebView,
 * bloqueurs de pop-up) refusent les nouveaux onglets : dans ce cas on ouvre la page dans l'onglet courant,
 * pour que l'utilisateur puisse toujours aller sur la source.
 */
export function openExternal(e: { preventDefault: () => void; button?: number; ctrlKey?: boolean; metaKey?: boolean; shiftKey?: boolean },
                             url: string): void {
  // clic du milieu / Ctrl+clic : comportement natif du navigateur
  if (e.button === 1 || e.ctrlKey || e.metaKey || e.shiftKey) return
  e.preventDefault()
  let w: Window | null = null
  try { w = window.open(url, '_blank') } catch { w = null }
  if (w) {
    try { w.opener = null } catch { /* ignore */ }
  } else {
    window.location.assign(url)
  }
}
