import ArrowBackIcon from '@mui/icons-material/ArrowBack'
import OpenInNewIcon from '@mui/icons-material/OpenInNew'
import { Alert, Box, Button, LinearProgress, Skeleton, Stack, Typography } from '@mui/material'
import DOMPurify from 'dompurify'
import { useEffect, useMemo, useRef, useState, type MouseEvent } from 'react'
import { api, errorMessage } from '../api/client'
import { LICENSE_LABELS } from '../api/labels'
import { track, openExternal } from '../api/tracking'
import type { ReaderPage } from '../api/types'
import { C } from '../theme'
import { BorderBox } from './Bits'

interface Props {
  resourceId: number
  canonicalUrl: string
  onProgress?: (percent: number) => void
}

/**
 * Lecteur intégré : affiche le contenu (licence compatible) dans la plateforme ; les liens du même site
 * restent dans le lecteur. Mesure le temps de lecture et le défilement atteint (événement DOC_READ).
 */
export default function DocReader({ resourceId, canonicalUrl, onProgress }: Props) {
  const [url, setUrl] = useState<string | null>(null)
  const [history, setHistory] = useState<string[]>([])
  const [page, setPage] = useState<ReaderPage | null>(null)
  const [err, setErr] = useState<string | null>(null)
  const [loading, setLoading] = useState(true)
  const [scroll, setScroll] = useState(0)
  const box = useRef<HTMLDivElement>(null)

  useEffect(() => {
    let alive = true
    setLoading(true); setErr(null)
    api.get<ReaderPage>(`/resources/${resourceId}/read`, { params: url ? { url } : {}, timeout: 30_000 })
      .then((r) => { if (alive) { setPage(r.data); setScroll(0); box.current?.scrollTo({ top: 0 }) } })
      .catch((e) => { if (alive) setErr(errorMessage(e)) })
      .finally(() => { if (alive) setLoading(false) })
    return () => { alive = false }
  }, [resourceId, url])

  // Mesure de lecture : temps passé et défilement maximal, envoyés à la sortie de la page lue
  useEffect(() => {
    if (!page?.readable) return
    const started = Date.now()
    let maxScroll = 0
    const el = box.current
    const onScroll = () => {
      if (!el) return
      const total = el.scrollHeight - el.clientHeight
      const pct = total <= 0 ? 100 : Math.min(100, Math.round((el.scrollTop / total) * 100))
      if (pct > maxScroll) { maxScroll = pct; setScroll(pct) }
    }
    onScroll()
    el?.addEventListener('scroll', onScroll, { passive: true })
    const send = () => {
      const dwell = Date.now() - started
      if (dwell > 3000) {
        track({ type: 'DOC_READ', resourceId, value: maxScroll, dwellMs: dwell, metadata: page.url.slice(0, 900) })
        if (maxScroll >= 10) onProgress?.(maxScroll >= 90 ? 100 : maxScroll)
      }
    }
    const onHide = () => { if (document.visibilityState === 'hidden') send() }
    document.addEventListener('visibilitychange', onHide)
    return () => {
      el?.removeEventListener('scroll', onScroll)
      document.removeEventListener('visibilitychange', onHide)
      send()
    }
  // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [page])

  const html = useMemo(() => (page?.html ? DOMPurify.sanitize(page.html, { ADD_ATTR: ['data-reader', 'target'] }) : ''), [page])

  const onClick = (e: MouseEvent<HTMLDivElement>) => {
    const a = (e.target as HTMLElement).closest('a') as HTMLAnchorElement | null
    if (!a) return
    const href = a.getAttribute('href') ?? ''
    if (a.dataset.reader && page) {
      e.preventDefault()
      const [base, hash] = href.split('#')
      if (base === page.url.split('#')[0] && hash) {
        box.current?.querySelector(`[id="${CSS.escape(hash)}"]`)?.scrollIntoView({ behavior: 'smooth' })
        return
      }
      setHistory((h) => [...h, page.url])
      setUrl(base)
    } else if (href.startsWith('http')) {
      a.target = '_blank'
      a.rel = 'noopener noreferrer'
    }
  }

  const back = () => {
    setHistory((h) => {
      const prev = h[h.length - 1]
      setUrl(prev === canonicalUrl ? null : prev ?? null)
      return h.slice(0, -1)
    })
  }

  return (
    <BorderBox sx={{ mb: 3 }} title={
      <Stack direction="row" spacing={1} sx={{ alignItems: 'center', minWidth: 0 }}>
        {history.length > 0 && <Button size="small" variant="outlined" startIcon={<ArrowBackIcon />} onClick={back}>Retour</Button>}
        <Typography noWrap sx={{ fontWeight: 600, fontSize: 14 }}>{page?.title ?? 'Lecture intégrée'}</Typography>
      </Stack>
    } actions={page?.readable ? <Typography variant="caption" color="text.secondary" sx={{ whiteSpace: 'nowrap' }}>
      Lu à {scroll} % · {page.wordCount} mots</Typography> : undefined}>
      {page?.readable && <LinearProgress variant="determinate" value={scroll} sx={{ height: 2 }} color="secondary" />}
      {loading && <Box sx={{ p: 3 }}>{Array.from({ length: 6 }).map((_, i) => <Skeleton key={i} height={28} />)}</Box>}
      {!loading && err && <Alert severity="error" sx={{ m: 2 }}>{err}</Alert>}
      {!loading && page && !page.readable && (
        <Alert severity="info" sx={{ m: 2 }}>
          {page.reason}
          <Box sx={{ mt: 1 }}><Button size="small" variant="outlined" href={page.url} target="_blank" rel="noopener noreferrer"
            endIcon={<OpenInNewIcon />} onClick={(e) => { track({ type: 'OUTBOUND_CLICK', resourceId }); openExternal(e, page.url) }}>Consulter sur le site d'origine</Button></Box>
        </Alert>
      )}
      {!loading && page?.readable && (
        <>
          <Box ref={box} onClick={onClick} className="sth-prose"
            sx={{ px: { xs: 2, md: 4 }, py: 3, maxHeight: '78vh', overflowY: 'auto' }}
            dangerouslySetInnerHTML={{ __html: html }} />
          <Box sx={{ px: 2, py: 1.25, borderTop: `1px solid ${C.border}`, bgcolor: C.subtle, fontSize: 12, color: C.muted }}>
            Contenu reproduit depuis <b>{page.siteName}</b> — {page.license ?? 'licence de la source'} ({LICENSE_LABELS[page.licenseStatus]})
            {page.attribution ? ` · Attribution : ${page.attribution}` : ''} · Source : {page.url}
          </Box>
        </>
      )}
    </BorderBox>
  )
}
