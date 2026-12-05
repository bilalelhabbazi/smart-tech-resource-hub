import { Box, LinearProgress, Stack, Typography } from '@mui/material'
import { useEffect, useRef, useState } from 'react'
import { track } from '../api/tracking'

/* Typage minimal de l'API IFrame YouTube (https://developers.google.com/youtube/iframe_api_reference) */
interface YTPlayer {
  getCurrentTime(): number; getDuration(): number; getPlaybackRate(): number; destroy(): void
}
interface YTNamespace {
  Player: new (el: HTMLElement, opts: Record<string, unknown>) => YTPlayer
  PlayerState: { PLAYING: number; PAUSED: number; ENDED: number; BUFFERING: number }
}
declare global {
  interface Window { YT?: YTNamespace; onYouTubeIframeAPIReady?: () => void }
}

let apiPromise: Promise<YTNamespace> | null = null
function loadApi(): Promise<YTNamespace> {
  if (window.YT?.Player) return Promise.resolve(window.YT)
  if (!apiPromise) {
    apiPromise = new Promise((resolve) => {
      const prev = window.onYouTubeIframeAPIReady
      window.onYouTubeIframeAPIReady = () => { prev?.(); resolve(window.YT!) }
      const s = document.createElement('script')
      s.src = 'https://www.youtube.com/iframe_api'
      s.async = true
      document.head.appendChild(s)
    })
  }
  return apiPromise
}

const HEARTBEAT_MS = 15_000
const COMPLETE_RATIO = 0.9

interface Props {
  videoId?: string
  /** Playlist (ex. « Uploads » d'une chaîne) : lue dans le même lecteur. */
  playlistId?: string
  resourceId: number
  title: string
  /** Pourcentage de la vidéo atteint (position la plus avancée), pour mettre à jour la progression affichée. */
  onProgress?: (percent: number) => void
}

/**
 * Lecteur YouTube officiel + mesure réelle du visionnage :
 * lecture, pause, déplacements, vitesse, secondes de contenu réellement lues (heartbeat 15 s), fin de vidéo.
 */
export default function YouTubePlayer({ videoId, playlistId, resourceId, title, onProgress }: Props) {
  const host = useRef<HTMLDivElement>(null)
  const [stats, setStats] = useState({ watched: 0, maxPct: 0, duration: 0 })

  useEffect(() => {
    let player: YTPlayer | null = null
    let alive = true
    const watchSessionId = crypto.randomUUID()
    // État de mesure (hors React pour ne pas re-rendre à chaque seconde)
    let playing = false
    let watchedTotal = 0          // secondes de contenu lues
    let pendingWatched = 0        // non encore envoyées
    let lastTick = 0
    let lastPos = 0
    let maxPos = 0
    let completed = false
    let started = false
    let lastRate = 1
    let ticker: number | undefined
    let heartbeat: number | undefined

    const pos = () => (player ? player.getCurrentTime() : 0)
    const dur = () => (player ? player.getDuration() : 0)
    const base = () => ({ resourceId, watchSessionId, videoPosition: round(pos()), videoDuration: round(dur()) || undefined,
      playbackRate: player?.getPlaybackRate() })

    const tick = () => {
      if (!player || !playing) return
      const now = performance.now()
      const elapsed = (now - lastTick) / 1000
      lastTick = now
      const p = pos()
      const rate = player.getPlaybackRate()
      const expected = lastPos + elapsed * rate
      if (Math.abs(p - expected) > 2.5) {
        // Saut dans la vidéo : on ne compte pas le temps « sauté » comme regardé
        track({ type: 'VIDEO_SEEK', ...base(), seekFrom: round(lastPos) })
      } else if (elapsed > 0 && elapsed < 5) {
        const delta = Math.max(0, p - lastPos)
        watchedTotal += delta
        pendingWatched += delta
      }
      lastPos = p
      maxPos = Math.max(maxPos, p)
      const d = dur()
      if (d > 0 && !completed && maxPos / d >= COMPLETE_RATIO) {
        completed = true
        flush()
        track({ type: 'VIDEO_COMPLETE', ...base() })
      }
      if (alive) setStats({ watched: watchedTotal, maxPct: d > 0 ? Math.min(100, (maxPos / d) * 100) : 0, duration: d })
    }

    const flush = () => {
      if (pendingWatched >= 1) {
        track({ type: 'VIDEO_PROGRESS', value: round(pendingWatched), ...base(), videoPosition: round(maxPos) })
        pendingWatched = 0
        const d = dur()
        if (d > 0) onProgress?.(Math.round(Math.min(100, (maxPos / d) * 100)))
      }
    }

    const onState = (e: { data: number }) => {
      const S = window.YT!.PlayerState
      if (e.data === S.PLAYING) {
        playing = true
        lastTick = performance.now()
        lastPos = pos()
        track({ type: 'VIDEO_PLAY', ...base(), metadata: started ? 'resume' : 'start' })
        started = true
      } else if (e.data === S.PAUSED || e.data === S.ENDED) {
        tick()
        playing = false
        flush()
        if (e.data === S.PAUSED) track({ type: 'VIDEO_PAUSE', ...base() })
        if (e.data === S.ENDED && !completed) { completed = true; track({ type: 'VIDEO_COMPLETE', ...base() }) }
      } else if (e.data === S.BUFFERING) {
        tick()
      }
    }

    const onRate = (e: { data: number }) => {
      if (e.data !== lastRate) {
        lastRate = e.data
        track({ type: 'VIDEO_RATE', ...base(), playbackRate: e.data })
      }
    }

    const onHide = () => { if (document.visibilityState === 'hidden') { tick(); flush() } }

    loadApi().then((YT) => {
      if (!alive || !host.current) return
      // Le lecteur remplace l'élément cible par une iframe : on lui donne un nœud non géré par React
      const target = document.createElement('div')
      host.current.appendChild(target)
      player = new YT.Player(target, {
        ...(playlistId ? {} : { videoId }),
        width: '100%',
        height: '100%',
        playerVars: { rel: 0, modestbranding: 1, playsinline: 1, origin: window.location.origin,
          ...(playlistId ? { listType: 'playlist', list: playlistId } : {}) },
        events: { onStateChange: onState, onPlaybackRateChange: onRate },
      })
      ticker = window.setInterval(tick, 1000)
      heartbeat = window.setInterval(() => { tick(); flush() }, HEARTBEAT_MS)
    })
    document.addEventListener('visibilitychange', onHide)
    window.addEventListener('pagehide', onHide)

    return () => {
      alive = false
      tick()
      flush()
      window.clearInterval(ticker)
      window.clearInterval(heartbeat)
      document.removeEventListener('visibilitychange', onHide)
      window.removeEventListener('pagehide', onHide)
      try { player?.destroy() } catch { /* lecteur déjà détruit */ }
      if (host.current) host.current.innerHTML = ''
    }
  // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [videoId, playlistId, resourceId])

  return (
    <Box sx={{ mb: 2 }}>
      <Box sx={{ position: 'relative', pt: '56.25%', borderRadius: 2, overflow: 'hidden', bgcolor: '#000',
        '& iframe': { position: 'absolute', inset: 0, width: '100%', height: '100%', border: 0 } }}>
        <Box ref={host} aria-label={`Lecteur vidéo : ${title}`} sx={{ position: 'absolute', inset: 0 }} />
      </Box>
      {stats.watched > 0 && (
        <Stack direction="row" spacing={2} sx={{ alignItems: 'center', mt: 1 }}>
          <LinearProgress variant="determinate" value={stats.maxPct} sx={{ flexGrow: 1, height: 6, borderRadius: 3 }}
            aria-label="Position atteinte dans la vidéo" />
          <Typography variant="caption" color="text.secondary" sx={{ whiteSpace: 'nowrap' }}>
            Regardé : {fmt(stats.watched)} · {Math.round(stats.maxPct)} %{stats.duration ? ` de ${fmt(stats.duration)}` : ''}
          </Typography>
        </Stack>
      )}
    </Box>
  )
}

function round(v: number) {
  return Math.round(v * 10) / 10
}

function fmt(sec: number) {
  const s = Math.floor(sec)
  const h = Math.floor(s / 3600)
  const m = Math.floor((s % 3600) / 60)
  const r = s % 60
  return h ? `${h} h ${String(m).padStart(2, '0')} min` : `${m} min ${String(r).padStart(2, '0')} s`
}

// eslint-disable-next-line react-refresh/only-export-components
export { youtubeId } from './inPlatform'
