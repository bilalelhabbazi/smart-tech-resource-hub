import DescriptionOutlinedIcon from '@mui/icons-material/DescriptionOutlined'
import FolderIcon from '@mui/icons-material/Folder'
import ForkRightIcon from '@mui/icons-material/ForkRight'
import ScaleOutlinedIcon from '@mui/icons-material/ScaleOutlined'
import StarBorderIcon from '@mui/icons-material/StarBorder'
import { Alert, Box, Breadcrumbs, Link, Skeleton, Stack, Typography } from '@mui/material'
import DOMPurify from 'dompurify'
import { useEffect, useMemo, useState, type MouseEvent } from 'react'
import { api, errorMessage } from '../api/client'
import { track } from '../api/tracking'
import type { RepoContent, RepoView } from '../api/types'
import { C } from '../theme'
import { BorderBox, TechDot } from './Bits'

function Html({ html, onNavigate }: { html: string; onNavigate: (path: string) => void }) {
  const clean = useMemo(() => DOMPurify.sanitize(html, { ADD_ATTR: ['data-repo-path'] }), [html])
  const onClick = (e: MouseEvent<HTMLDivElement>) => {
    const a = (e.target as HTMLElement).closest('a') as HTMLAnchorElement | null
    if (!a) return
    if (a.dataset.repoPath !== undefined) { e.preventDefault(); onNavigate(a.dataset.repoPath) }
    else if ((a.getAttribute('href') ?? '').startsWith('http')) { a.target = '_blank'; a.rel = 'noopener noreferrer' }
  }
  return <Box className="sth-prose" onClick={onClick} sx={{ p: { xs: 2, md: 4 } }} dangerouslySetInnerHTML={{ __html: clean }} />
}

function fmtSize(n: number) {
  return n < 1024 ? `${n} o` : n < 1024 * 1024 ? `${(n / 1024).toFixed(1)} Ko` : `${(n / 1024 / 1024).toFixed(1)} Mo`
}

/** Explorateur de dépôt intégré : README, dossiers et fichiers, sans quitter la plateforme. */
export default function RepoExplorer({ resourceId }: { resourceId: number }) {
  const [repo, setRepo] = useState<RepoView | null>(null)
  const [path, setPath] = useState('')
  const [content, setContent] = useState<RepoContent | null>(null)
  const [err, setErr] = useState<string | null>(null)
  const [loading, setLoading] = useState(true)

  useEffect(() => {
    api.get<RepoView>(`/resources/${resourceId}/repo`, { timeout: 30_000 }).then((r) => setRepo(r.data)).catch((e) => setErr(errorMessage(e)))
  }, [resourceId])

  useEffect(() => {
    let alive = true
    setLoading(true)
    api.get<RepoContent>(`/resources/${resourceId}/repo/contents`, { params: { path }, timeout: 30_000 })
      .then((r) => { if (alive) { setContent(r.data); setErr(null) } })
      .catch((e) => { if (alive) setErr(errorMessage(e)) })
      .finally(() => { if (alive) setLoading(false) })
    if (path) track({ type: 'REPO_FILE_VIEW', resourceId, metadata: path.slice(0, 900) })
    return () => { alive = false }
  }, [resourceId, path])

  const go = (p: string) => { setPath(p.replace(/^\/+|\/+$/g, '')); window.scrollTo({ top: 0 }) }
  const parts = path ? path.split('/') : []
  const lines = content?.text ? content.text.replace(/\n$/, '').split('\n') : []

  return (
    <Box sx={{ mb: 3 }}>
      {repo && (
        <Stack direction="row" sx={{ flexWrap: 'wrap', columnGap: 2.5, rowGap: 0.5, mb: 1.5, fontSize: 14, color: C.muted, alignItems: 'center' }}>
          {repo.language && <TechDot name={repo.language} />}
          <Stack direction="row" spacing={0.5} sx={{ alignItems: 'center' }}><StarBorderIcon sx={{ fontSize: 16 }} /><b style={{ color: C.fg }}>{repo.stars.toLocaleString('fr-FR')}</b><span>étoiles</span></Stack>
          <Stack direction="row" spacing={0.5} sx={{ alignItems: 'center' }}><ForkRightIcon sx={{ fontSize: 16 }} /><b style={{ color: C.fg }}>{repo.forks.toLocaleString('fr-FR')}</b><span>forks</span></Stack>
          {repo.license && <Stack direction="row" spacing={0.5} sx={{ alignItems: 'center' }}><ScaleOutlinedIcon sx={{ fontSize: 16 }} /><span>{repo.license}</span></Stack>}
          <span>Branche : {repo.defaultBranch}</span>
        </Stack>
      )}
      {err && <Alert severity="warning" sx={{ mb: 2 }}>{err}</Alert>}

      <BorderBox title={
        <Breadcrumbs sx={{ fontSize: 14 }}>
          <Link component="button" onClick={() => go('')} sx={{ fontWeight: 600, fontSize: 14 }}>{repo?.repo ?? 'dépôt'}</Link>
          {parts.map((p, i) => i === parts.length - 1
            ? <Typography key={i} sx={{ fontSize: 14, fontWeight: 600, color: C.fg }}>{p}</Typography>
            : <Link key={i} component="button" onClick={() => go(parts.slice(0, i + 1).join('/'))} sx={{ fontSize: 14 }}>{p}</Link>)}
        </Breadcrumbs>
      } actions={content?.type === 'file' && content.size ? <Typography variant="caption" color="text.secondary">{lines.length ? `${lines.length} lignes · ` : ''}{fmtSize(content.size)}</Typography> : undefined}>
        {loading && <Box sx={{ p: 2 }}>{Array.from({ length: 6 }).map((_, i) => <Skeleton key={i} height={30} />)}</Box>}
        {!loading && content?.type === 'dir' && (
          <Box component="ul" sx={{ m: 0, p: 0, listStyle: 'none' }}>
            {path && (
              <Box component="li" sx={{ px: 2, py: 1, borderBottom: `1px solid ${C.borderMuted}` }}>
                <Link component="button" onClick={() => go(parts.slice(0, -1).join('/'))} sx={{ fontSize: 14 }}>..</Link>
              </Box>
            )}
            {content.entries?.map((e) => (
              <Stack component="li" key={e.path} direction="row" spacing={1.5}
                sx={{ px: 2, py: 1, alignItems: 'center', borderBottom: `1px solid ${C.borderMuted}`, '&:last-child': { borderBottom: 0 },
                  '&:hover': { bgcolor: C.subtle } }}>
                {e.type === 'dir' ? <FolderIcon sx={{ fontSize: 16, color: '#54aeff' }} /> : <DescriptionOutlinedIcon sx={{ fontSize: 16, color: C.muted }} />}
                {e.type === 'dir' || e.type === 'file'
                  ? <Link component="button" onClick={() => go(e.path)} sx={{ fontSize: 14, color: C.fg, textAlign: 'left', '&:hover': { color: C.accent } }}>{e.name}</Link>
                  : <Typography sx={{ fontSize: 14, color: C.muted }}>{e.name} ({e.type})</Typography>}
                <Box sx={{ flexGrow: 1 }} />
                {e.type === 'file' && <Typography variant="caption" color="text.secondary">{fmtSize(e.size)}</Typography>}
              </Stack>
            ))}
          </Box>
        )}
        {!loading && content?.type === 'file' && (
          content.html ? <Html html={content.html} onNavigate={go} />
            : content.imageUrl ? <Box sx={{ p: 3, textAlign: 'center', bgcolor: C.subtle }}><Box component="img" src={content.imageUrl} alt={content.fileName ?? ''} sx={{ maxWidth: '100%' }} /></Box>
              : content.tooLarge ? <Alert severity="info" sx={{ m: 2 }}>Fichier trop volumineux pour l'aperçu ({fmtSize(content.size)}).</Alert>
                : content.binary ? <Alert severity="info" sx={{ m: 2 }}>Fichier binaire : aperçu indisponible.</Alert>
                  : (
                    <Box className="sth-code" sx={{ py: 1, maxHeight: '75vh' }} aria-label={`Code source ${content.fileName}`}>
                      <div className="ln">{lines.map((_, i) => <div key={i}>{i + 1}</div>)}</div>
                      <div className="src">{lines.map((l, i) => <div key={i}>{l || ' '}</div>)}</div>
                    </Box>
                  )
        )}
      </BorderBox>

      {!path && repo?.readmeHtml && (
        <BorderBox title={<Stack direction="row" spacing={1} sx={{ alignItems: 'center' }}><DescriptionOutlinedIcon sx={{ fontSize: 16 }} /><span>README</span></Stack>} sx={{ mt: 2 }}>
          <Html html={repo.readmeHtml} onNavigate={go} />
        </BorderBox>
      )}
    </Box>
  )
}
