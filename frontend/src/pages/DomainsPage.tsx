import ArrowBackIcon from '@mui/icons-material/ArrowBack'
import { Alert, Box, Button, Link, Skeleton, Stack, Typography } from '@mui/material'
import { useEffect, useState } from 'react'
import { Link as RouterLink, useParams } from 'react-router-dom'
import { api, errorMessage } from '../api/client'
import { TYPE_LABELS } from '../api/labels'
import type { Domain, Guide, ResourceType } from '../api/types'
import { BannerSearch, BorderBox, Label, PageBanner, SectionTitle, Topic, TypeIcon } from '../components/Bits'
import DomainTile, { DomainIcon } from '../components/DomainTile'
import { C } from '../theme'

const q = (name: string) => `/catalog?q=${encodeURIComponent(name)}`

/** Liste des domaines du catalogue (feuilles « Domaines_Technologies » et « Fondamentaux »). */
export default function DomainsPage() {
  const [domains, setDomains] = useState<Domain[] | null>(null)
  const [guide, setGuide] = useState<Guide | null>(null)
  const [err, setErr] = useState<string | null>(null)

  useEffect(() => {
    api.get<Domain[]>('/taxonomy/domains').then((r) => setDomains(r.data)).catch((e) => setErr(errorMessage(e)))
    api.get<Guide>('/taxonomy/guide').then((r) => setGuide(r.data)).catch(() => undefined)
  }, [])

  const total = domains?.reduce((n, d) => n + d.resourceCount, 0) ?? 0
  const subs = domains?.reduce((n, d) => n + d.subdomains.length, 0) ?? 0

  return (
    <Box>
      <PageBanner crumbs={[{ label: 'Accueil', to: '/' }, { label: 'Domaines' }]}
        title="Domaines de l'informatique"
        description={domains ? `${domains.length} domaines · ${subs} sous-domaines · ${total} ressources consultables dans la plateforme` : 'Chargement…'}>
        <BannerSearch />
      </PageBanner>
      {err && <Alert severity="error" sx={{ mb: 2 }}>{err}</Alert>}
      <SectionTitle>Tous les domaines</SectionTitle>
      <Box sx={{ display: 'grid', gap: 2, gridTemplateColumns: { xs: '1fr', sm: 'repeat(2, minmax(0,1fr))', md: 'repeat(3, minmax(0,1fr))', lg: 'repeat(4, minmax(0,1fr))' } }}>
        {!domains && Array.from({ length: 8 }).map((_, i) => <Skeleton key={i} variant="rounded" height={210} />)}
        {domains?.map((d) => <DomainTile key={d.id} d={d} />)}
      </Box>

      {guide && guide.levels.length > 0 && (
        <BorderBox title="Niveaux indicatifs" sx={{ mt: 5 }}>
          <Box sx={{ display: 'grid', gridTemplateColumns: { xs: '1fr', md: 'repeat(4, 1fr)' } }}>
            {guide.levels.map((l, i) => (
              <Box key={l.level} sx={{ p: 2, borderLeft: { md: i ? `1px solid ${C.borderMuted}` : 0 }, borderTop: { xs: i ? `1px solid ${C.borderMuted}` : 0, md: 0 } }}>
                <Typography sx={{ fontWeight: 600, mb: 1 }}>{l.level}</Typography>
                <Typography sx={{ fontSize: 13, mb: 1 }}>{l.expectations}</Typography>
                <Typography sx={{ fontSize: 12, color: C.muted }}><b>Livrables :</b> {l.deliverables}</Typography>
                <Typography sx={{ fontSize: 12, color: C.muted, mt: 0.5 }}><b>Progresser :</b> {l.howToProgress}</Typography>
              </Box>
            ))}
          </Box>
        </BorderBox>
      )}
      {guide && guide.notes.length > 0 && (
        <Box component="ul" sx={{ mt: 3, pl: 2.5, color: C.muted, fontSize: 13 }}>
          {guide.notes.map((n) => <li key={n.topic}><b>{n.topic}</b> — {n.note}</li>)}
        </Box>
      )}
    </Box>
  )
}

function Chips({ title, items }: { title: string; items: string[] }) {
  if (!items.length) return null
  return (
    <Box sx={{ mb: 1.25 }}>
      <Typography sx={{ fontSize: 12, fontWeight: 600, color: C.muted, mb: 0.5 }}>{title}</Typography>
      <Stack direction="row" sx={{ flexWrap: 'wrap', gap: 0.75 }}>
        {items.map((t) => <Topic key={t} name={t} to={q(t)} />)}
      </Stack>
    </Box>
  )
}

/** Détail d'un domaine : sous-domaines, langages, frameworks, outils, métiers et ressources par type. */
export function DomainPage() {
  const { slug } = useParams()
  const [d, setD] = useState<Domain | null>(null)
  const [err, setErr] = useState<string | null>(null)

  useEffect(() => {
    setD(null)
    api.get<Domain>(`/taxonomy/domains/${slug}`).then((r) => setD(r.data)).catch((e) => setErr(errorMessage(e)))
  }, [slug])

  useEffect(() => {
    if (d && window.location.hash) document.getElementById(window.location.hash.slice(1))?.scrollIntoView({ block: 'start' })
  }, [d])

  if (err) return <Alert severity="error">{err}</Alert>
  if (!d) return <Skeleton variant="rounded" height={400} />

  return (
    <Box>
      <PageBanner crumbs={[{ label: 'Accueil', to: '/' }, { label: 'Domaines', to: '/domains' }, { label: d.name }]}
        title={d.name} description={d.description}>
        <BannerSearch extra={{ domain: d.slug }} placeholder={`Rechercher dans ${d.name}…`} />
      </PageBanner>
      <Stack direction={{ xs: 'column', sm: 'row' }} sx={{ mb: 3, gap: 2, alignItems: { sm: 'center' } }}>
        <DomainIcon slug={d.slug} size={44} />
        <Typography sx={{ flexGrow: 1, color: C.muted }}>
          <b style={{ color: C.heading }}>{d.subdomains.length}</b> sous-domaines · <b style={{ color: C.heading }}>{d.resourceCount}</b> ressources
        </Typography>
        <Button component={RouterLink} to="/domains" startIcon={<ArrowBackIcon />} variant="text">Tous les domaines</Button>
        <Button component={RouterLink} to={`/catalog?domain=${d.slug}`} variant="contained">Voir les {d.resourceCount} ressources</Button>
      </Stack>
      <Stack spacing={2}>
        {d.subdomains.map((s) => (
          <Box key={s.slug} id={s.slug} sx={{ scrollMarginTop: 90 }}>
            <BorderBox title={s.name}
              actions={<Stack direction="row" sx={{ gap: 1, alignItems: 'center' }}>
                {s.levelHint && <Label>{s.levelHint}</Label>}
                <Link component={RouterLink} to={`/catalog?category=${s.slug}`} sx={{ fontSize: 13, fontWeight: 400 }}>
                  {s.resourceCount} ressource{s.resourceCount > 1 ? 's' : ''} →
                </Link>
              </Stack>}>
              <Box sx={{ p: 2, display: 'grid', gap: 2, gridTemplateColumns: { xs: '1fr', md: 'minmax(0,2fr) minmax(0,1fr)' } }}>
                <Box>
                  {s.description && <Typography sx={{ fontSize: 14, mb: 1.5 }}>{s.description}</Typography>}
                  <Chips title="Langages / standards" items={s.languages} />
                  <Chips title="Frameworks / plateformes" items={s.frameworks} />
                  <Chips title="Outils / logiciels" items={s.tools} />
                </Box>
                <Box>
                  {s.careers.length > 0 && (
                    <Box sx={{ mb: 2 }}>
                      <Typography sx={{ fontSize: 12, fontWeight: 600, color: C.muted, mb: 0.5 }}>Métiers associés</Typography>
                      {s.careers.map((c) => <Typography key={c} sx={{ fontSize: 13 }}>· {c}</Typography>)}
                    </Box>
                  )}
                  <Typography sx={{ fontSize: 12, fontWeight: 600, color: C.muted, mb: 0.5 }}>Ressources par type</Typography>
                  {Object.keys(s.typeCounts).length === 0 && <Typography sx={{ fontSize: 13, color: C.muted }}>Aucune ressource pour l'instant.</Typography>}
                  {Object.entries(s.typeCounts).map(([t, n]) => (
                    <Link key={t} component={RouterLink} to={`/catalog?category=${s.slug}&type=${t}`}
                      sx={{ display: 'flex', alignItems: 'center', gap: 1, fontSize: 13, color: C.fg, py: 0.25 }}>
                      <TypeIcon type={t as ResourceType} />{TYPE_LABELS[t as ResourceType] ?? t}
                      <Box component="span" sx={{ ml: 'auto', color: C.muted }}>{n}</Box>
                    </Link>
                  ))}
                </Box>
              </Box>
            </BorderBox>
          </Box>
        ))}
      </Stack>
    </Box>
  )
}
