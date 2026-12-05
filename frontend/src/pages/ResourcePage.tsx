import FavoriteIcon from '@mui/icons-material/Favorite'
import FavoriteBorderIcon from '@mui/icons-material/FavoriteBorder'
import LinkIcon from '@mui/icons-material/Link'
import OpenInNewIcon from '@mui/icons-material/OpenInNew'
import ScaleOutlinedIcon from '@mui/icons-material/ScaleOutlined'
import StarIcon from '@mui/icons-material/Star'
import { Alert, Box, Button, ButtonGroup, CircularProgress, Divider, Link, Rating as MuiRating, Slider, Stack, TextField,
  Typography } from '@mui/material'
import { useEffect, useRef, useState, type ReactNode } from 'react'
import { Link as RouterLink, useParams } from 'react-router-dom'
import { api, errorMessage } from '../api/client'
import { duration, LANG_LABELS, LEVEL_LABELS, LICENSE_LABELS, STATUS_LABELS, TYPE_LABELS } from '../api/labels'
import { track, openExternal } from '../api/tracking'
import type { Page, Rating, ResourceDetail, UserResourceState } from '../api/types'
import { BorderBox, Breadcrumbs, Label, TechDot, Topic, TypeBadge, techSlug } from '../components/Bits'
import RecoRow from '../components/RecoRow'
import DocReader from '../components/DocReader'
import { viewerFor, youtubeId, youtubePlaylist } from '../components/inPlatform'
import RepoExplorer from '../components/RepoExplorer'
import YouTubePlayer from '../components/YouTubePlayer'
import { useAuth } from '../context/AuthContext'
import { useNotify } from '../context/Notify'
import { C, techColor, TYPE_COLORS } from '../theme'

function AboutLine({ icon, children }: { icon?: ReactNode; children: ReactNode }) {
  return (
    <Stack direction="row" spacing={1} sx={{ alignItems: 'center', color: C.muted, fontSize: 14, mt: 1 }}>
      {icon}<Box component="span" sx={{ minWidth: 0 }}>{children}</Box>
    </Stack>
  )
}

export default function ResourcePage() {
  const { id } = useParams()
  const rid = Number(id)
  const { user } = useAuth()
  const notify = useNotify()
  const [r, setR] = useState<ResourceDetail | null>(null)
  const [err, setErr] = useState<string | null>(null)
  const [state, setState] = useState<UserResourceState | null>(null)
  const [ratings, setRatings] = useState<Page<Rating> | null>(null)
  const [comment, setComment] = useState('')
  const [progress, setProgress] = useState(0)
  const opened = useRef(Date.now())

  useEffect(() => {
    setR(null); setErr(null)
    api.get<ResourceDetail>(`/resources/${rid}`).then((x) => setR(x.data)).catch((e) => setErr(errorMessage(e)))
    api.get<Page<Rating>>(`/resources/${rid}/ratings`).then((x) => setRatings(x.data)).catch(() => undefined)
    opened.current = Date.now()
    // VIEW avec temps passé sur la fiche (sur la plateforme uniquement)
    return () => track({ type: 'VIEW', resourceId: rid, dwellMs: Date.now() - opened.current })
  }, [rid])

  useEffect(() => {
    if (!user) { setState(null); return }
    api.get<UserResourceState>(`/resources/${rid}/me`).then((x) => {
      setState(x.data); setComment(x.data.myComment ?? ''); setProgress(x.data.progressPercent ?? 0)
    }).catch(() => undefined)
  }, [rid, user])

  if (err) return <Alert severity="error">{err}</Alert>
  if (!r) return <Box sx={{ display: 'grid', placeItems: 'center', py: 10 }}><CircularProgress /></Box>

  // Affichage dans la plateforme selon la source et la licence (vidéo, playlist, dépôt, lecteur, ou lien seul)
  const viewer = viewerFor(r)
  const videoId = youtubeId(r.embedUrl) ?? youtubeId(r.canonicalUrl)
  const playlistId = youtubePlaylist(r.embedUrl)
  const syncProgress = (p: number) => { if (user) setProgress((cur) => Math.max(cur, p >= 90 ? 100 : p)) }

  const toggleFav = async () => {
    if (!state) return
    try {
      if (state.favorite) await api.delete(`/resources/${rid}/favorite`); else await api.put(`/resources/${rid}/favorite`)
      setState({ ...state, favorite: !state.favorite })
      setR({ ...r, favoritesCount: r.favoritesCount + (state.favorite ? -1 : 1) })
    } catch (e) { notify(errorMessage(e), 'error') }
  }
  const rate = async (score: number | null) => {
    if (!score || !state) return
    try {
      await api.put(`/resources/${rid}/rating`, { score, comment })
      setState({ ...state, myRating: score })
      api.get<Page<Rating>>(`/resources/${rid}/ratings`).then((x) => setRatings(x.data))
      notify('Merci pour votre avis')
    } catch (e) { notify(errorMessage(e), 'error') }
  }
  const saveProgress = async (p: number) => {
    try {
      await api.put(`/resources/${rid}/progress`, { percent: p })
      setState((s) => (s ? { ...s, progressPercent: p, progressStatus: p >= 100 ? 'COMPLETED' : 'IN_PROGRESS' } : s))
      notify(p >= 100 ? 'Ressource terminée' : 'Progression enregistrée')
    } catch (e) { notify(errorMessage(e), 'error') }
  }

  return (
    <>
      {/* En-tête : fil d'Ariane, pastille, titre, méta */}
      <Breadcrumbs items={[{ label: 'Accueil', to: '/' }, { label: 'Catalogue', to: '/catalog' },
        ...(r.category ? [{ label: r.category, to: `/catalog?q=${encodeURIComponent(r.category)}` }] : []), { label: r.title }]} />
      <Stack direction={{ xs: 'column', md: 'row' }} spacing={2} sx={{ justifyContent: 'space-between', alignItems: { md: 'center' },
        p: { xs: 2, md: 3 }, mb: 3, border: `1px solid ${C.border}`, borderRadius: '6px', boxShadow: C.shadow, bgcolor: C.canvas,
        borderTop: `4px solid ${TYPE_COLORS[r.resourceType] ?? C.accent}` }}>
        <Stack direction="row" spacing={2} sx={{ alignItems: 'center', minWidth: 0 }}>
          <TypeBadge type={r.resourceType} size={56} />
          <Box sx={{ minWidth: 0 }}>
            <Typography component="h1" sx={{ fontSize: { xs: 20, md: 24 }, fontWeight: 700, color: C.heading, wordBreak: 'break-word', lineHeight: 1.3 }}>{r.title}</Typography>
            <Stack direction="row" sx={{ alignItems: 'center', gap: 1, mt: 0.75, flexWrap: 'wrap' }}>
              <Label color={TYPE_COLORS[r.resourceType]}>{TYPE_LABELS[r.resourceType]}</Label>
              {r.status !== 'ACTIVE' && <Label color={C.attention}>{STATUS_LABELS[r.status]}</Label>}
              {r.publisher && <Link component={RouterLink} to={`/catalog?q=${encodeURIComponent(r.publisher)}`} sx={{ fontSize: 14, fontWeight: 600 }}>{r.publisher}</Link>}
            </Stack>
          </Box>
        </Stack>
        <Stack direction="row" spacing={1} sx={{ flexShrink: 0 }}>
          {user && state ? (
            <ButtonGroup variant="outlined" size="small">
              <Button onClick={toggleFav} aria-pressed={state.favorite}
                startIcon={state.favorite ? <FavoriteIcon sx={{ color: '#d0021b' }} /> : <FavoriteBorderIcon />}>
                {state.favorite ? 'Favori' : 'Favori'}
              </Button>
              <Button disabled sx={{ '&.Mui-disabled': { color: C.fg } }}>{r.favoritesCount}</Button>
            </ButtonGroup>
          ) : (
            <Button size="small" variant="outlined" component={RouterLink} to={`/login?next=/resources/${r.id}`} startIcon={<FavoriteBorderIcon />}>
              Favori · {r.favoritesCount}
            </Button>
          )}
          <Button size="small" variant="contained" endIcon={<OpenInNewIcon />} href={r.canonicalUrl} target="_blank"
            rel="noopener noreferrer" onClick={(e) => { track({ type: 'OUTBOUND_CLICK', resourceId: r.id }); openExternal(e, r.canonicalUrl) }}>
            Ouvrir la source
          </Button>
        </Stack>
      </Stack>

      <Box sx={{ display: 'grid', gridTemplateColumns: { xs: '1fr', md: 'minmax(0,1fr) 296px' }, gap: 3, mb: 5 }}>
        <Box sx={{ minWidth: 0 }}>
          {viewer === 'video' && videoId && <YouTubePlayer videoId={videoId} resourceId={r.id} title={r.title} onProgress={syncProgress} />}
          {viewer === 'playlist' && playlistId && <YouTubePlayer playlistId={playlistId} resourceId={r.id} title={r.title} onProgress={syncProgress} />}
          {viewer === 'repo' && <RepoExplorer resourceId={r.id} />}
          {viewer === 'reader' && <DocReader resourceId={r.id} canonicalUrl={r.canonicalUrl} onProgress={syncProgress} />}
          {viewer === 'link' && (
            <Alert severity="info" sx={{ mb: 3 }}>
              La licence de cette ressource ({LICENSE_LABELS[r.licenseStatus]}) n'autorise pas la reproduction de son contenu :
              seule la consultation sur le site d'origine est possible.
            </Alert>
          )}
          <BorderBox title={<Stack direction="row" spacing={1} sx={{ alignItems: 'center' }}><span>Fiche</span></Stack>}>
            <Box sx={{ p: { xs: 2, md: 4 } }}>
              <Typography variant="h5" component="h2" sx={{ pb: 1, mb: 2, borderBottom: `1px solid ${C.borderMuted}` }}>{r.title}</Typography>
              <Typography sx={{ whiteSpace: 'pre-line', lineHeight: 1.6, fontSize: 16 }}>{r.description || 'Pas de description.'}</Typography>
              <Box component="ul" sx={{ mt: 3, pl: 3, color: C.fg, '& li': { mb: 0.5 } }}>
                {r.author && <li><b>Auteur :</b> {r.author}</li>}
                {r.level && <li><b>Niveau :</b> {LEVEL_LABELS[r.level]}</li>}
                {duration(r.estimatedDuration) && <li><b>Durée estimée :</b> {duration(r.estimatedDuration)}</li>}
                {r.language && <li><b>Langue :</b> {LANG_LABELS[r.language] ?? r.language}</li>}
                {r.publishedAt && <li><b>Publication :</b> {new Date(r.publishedAt).toLocaleDateString('fr-FR')}</li>}
              </Box>
            </Box>
          </BorderBox>

          {user && state && (
            <BorderBox title="Votre suivi" sx={{ mt: 3 }}>
              <Box sx={{ p: 2, display: 'grid', gridTemplateColumns: { xs: '1fr', sm: '1fr 1fr' }, gap: 3 }}>
                <Box>
                  <Typography variant="subtitle2" sx={{ mb: 0.5 }}>Votre note</Typography>
                  <MuiRating value={state.myRating} onChange={(_, v) => rate(v)} />
                  <TextField size="small" fullWidth multiline minRows={2} placeholder="Laisser un avis (facultatif)" value={comment}
                    onChange={(e) => setComment(e.target.value)} sx={{ mt: 1 }} slotProps={{ htmlInput: { maxLength: 2000 } }} />
                  <Button size="small" variant="outlined" sx={{ mt: 1 }} disabled={!state.myRating} onClick={() => rate(state.myRating)}>
                    Publier l'avis
                  </Button>
                </Box>
                <Box>
                  <Typography variant="subtitle2" sx={{ mb: 0.5 }}>Progression : {progress} %</Typography>
                  <Slider value={progress} step={10} marks min={0} max={100} onChange={(_, v) => setProgress(v as number)}
                    onChangeCommitted={(_, v) => saveProgress(v as number)} aria-label="Progression" color="secondary" />
                  <Typography variant="caption" color="text.secondary">
                    {viewer === 'link' || viewer === 'repo' ? 'Indiquez où vous en êtes.' : 'Mise à jour automatiquement pendant la lecture.'}
                  </Typography>
                </Box>
              </Box>
            </BorderBox>
          )}

          {ratings && ratings.content.length > 0 && (
            <BorderBox title={`${ratings.totalElements} avis`} sx={{ mt: 3 }}>
              {ratings.content.map((x) => (
                <Box key={x.id} sx={{ px: 2, py: 1.5, borderTop: `1px solid ${C.borderMuted}`, '&:first-of-type': { borderTop: 0 } }}>
                  <Stack direction="row" spacing={1} sx={{ alignItems: 'center' }}>
                    <Typography sx={{ fontWeight: 600, fontSize: 14 }}>{x.userName}</Typography>
                    <MuiRating value={x.score} readOnly size="small" />
                    <Typography variant="caption" color="text.secondary">{new Date(x.updatedAt).toLocaleDateString('fr-FR')}</Typography>
                  </Stack>
                  {x.comment && <Typography variant="body2" sx={{ mt: 0.5 }}>{x.comment}</Typography>}
                </Box>
              ))}
            </BorderBox>
          )}
        </Box>

        {/* Barre latérale « À propos » */}
        <Box component="aside">
          <Typography sx={{ fontWeight: 600, fontSize: 16, mb: 1 }}>À propos</Typography>
          <Typography sx={{ fontSize: 16, mb: 1.5 }}>{r.description?.split(/(?<=\.)\s/)[0]}</Typography>
          <Link href={r.canonicalUrl} target="_blank" rel="noopener noreferrer" sx={{ fontWeight: 600, fontSize: 14, display: 'flex',
            alignItems: 'center', gap: 0.5, wordBreak: 'break-all' }} onClick={(e) => { track({ type: 'OUTBOUND_CLICK', resourceId: r.id }); openExternal(e, r.canonicalUrl) }}>
            <LinkIcon sx={{ fontSize: 16 }} />{r.canonicalUrl.replace(/^https?:\/\//, '')}
          </Link>
          {r.technologies.length + r.tags.length > 0 && (
            <Stack direction="row" sx={{ flexWrap: 'wrap', gap: 0.75, my: 2 }}>
              {r.technologies.map((t) => <Topic key={t} name={t.toLowerCase()} to={`/catalog?technology=${techSlug(t)}`} />)}
              {r.tags.map((t) => <Topic key={'#' + t} name={t} />)}
            </Stack>
          )}
          <AboutLine icon={<ScaleOutlinedIcon sx={{ fontSize: 16 }} />}>{r.license ?? 'Licence non précisée'} · {LICENSE_LABELS[r.licenseStatus]}</AboutLine>
          <AboutLine icon={<StarIcon sx={{ fontSize: 16 }} />}>
            {r.averageRating ? <><b style={{ color: C.fg }}>{r.averageRating}</b>/5 · </> : null}{r.ratingsCount} avis
          </AboutLine>
          <AboutLine icon={<FavoriteBorderIcon sx={{ fontSize: 16 }} />}><b style={{ color: C.fg }}>{r.favoritesCount}</b> favoris</AboutLine>
          {r.attribution && <AboutLine>Attribution : {r.attribution}</AboutLine>}
          {r.usageNotes && <Typography variant="caption" component="p" color="text.secondary" sx={{ mt: 1 }}>{r.usageNotes}</Typography>}

          <Divider sx={{ my: 2 }} />
          <Typography sx={{ fontWeight: 600, fontSize: 16, mb: 1 }}>Provenance</Typography>
          <AboutLine>Source : <b style={{ color: C.fg }}>{r.sourceName ?? '—'}</b></AboutLine>
          <AboutLine>Collectée le {new Date(r.collectedAt).toLocaleDateString('fr-FR')}</AboutLine>
          {r.lastCheckedAt && <AboutLine>Lien vérifié le {new Date(r.lastCheckedAt).toLocaleDateString('fr-FR')}</AboutLine>}

          {r.technologies.length > 0 && <>
            <Divider sx={{ my: 2 }} />
            <Typography sx={{ fontWeight: 600, fontSize: 16, mb: 1 }}>Technologies</Typography>
            <Box sx={{ display: 'flex', height: 8, borderRadius: 4, overflow: 'hidden', mb: 1 }}>
              {r.technologies.map((t) => <Box key={t} sx={{ flexGrow: 1, bgcolor: techColor(t) }} />)}
            </Box>
            <Stack direction="row" sx={{ flexWrap: 'wrap', columnGap: 2, rowGap: 0.5 }}>
              {r.technologies.map((t) => <TechDot key={t} name={t} />)}
            </Stack>
          </>}
        </Box>
      </Box>

      <Divider sx={{ mb: 3 }} />
      <RecoRow title="Ressources similaires" slot="similar" params={{ resourceId: r.id }} />
    </>
  )
}

