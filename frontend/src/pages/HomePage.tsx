import { Avatar, Box, Button, Link, Stack, Typography } from '@mui/material'
import { useEffect, useState } from 'react'
import { Link as RouterLink } from 'react-router-dom'
import { api } from '../api/client'
import type { Domain, Progress, Taxonomy } from '../api/types'
import { BannerSearch, BorderBox, PageBanner, SectionTitle, Topic } from '../components/Bits'
import DomainTile from '../components/DomainTile'
import RecoRow from '../components/RecoRow'
import { useAuth } from '../context/AuthContext'
import { C } from '../theme'

const FEATURED = ['python', 'java', 'javascript', 'react', 'spring-boot', 'docker', 'kubernetes', 'machine-learning', 'postgresql', 'git', 'typescript', 'sql']

export default function HomePage() {
  const { user } = useAuth()
  const [tax, setTax] = useState<Taxonomy | null>(null)
  const [domains, setDomains] = useState<Domain[]>([])
  const [tech, setTech] = useState<string | null>(null)
  const [progress, setProgress] = useState<Progress[]>([])

  useEffect(() => {
    api.get<Taxonomy>('/taxonomy').then((r) => {
      setTax(r.data)
      const first = r.data.technologies.find((t) => t.slug === 'python') ?? r.data.technologies[0]
      if (first) setTech(first.slug)
    }).catch(() => undefined)
    api.get<Domain[]>('/taxonomy/domains').then((r) => setDomains(r.data)).catch(() => undefined)
  }, [])
  useEffect(() => {
    if (user) api.get<Progress[]>('/me/progress').then((r) => setProgress(Array.isArray(r.data) ? r.data : [])).catch(() => undefined)
  }, [user])

  const featured = (tax?.technologies ?? []).filter((t) => FEATURED.includes(t.slug))
  const topDomains = [...domains].filter((d) => d.resourceCount > 0).sort((a, b) => b.resourceCount - a.resourceCount).slice(0, 8)
  const total = domains.reduce((n, d) => n + d.resourceCount, 0)
  const inProgress = progress.filter((p) => p.status === 'IN_PROGRESS')

  return (
    <>
      <PageBanner
        title={user ? `Bonjour ${user.displayName.split(' ')[0]}` : 'Toutes vos ressources tech, au même endroit'}
        description={user
          ? 'Reprenez votre parcours, découvrez vos recommandations et explorez de nouveaux domaines.'
          : `Cours, documentations officielles, dépôts GitHub, vidéos et certifications — ${total || 'des centaines de'} ressources organisées par domaine et par métier.`}>
        <BannerSearch />
        <Stack direction="row" sx={{ justifyContent: 'center', flexWrap: 'wrap', gap: 1, mt: 2 }}>
          {['Python', 'Kubernetes', 'React', 'Power BI', 'Cybersécurité', 'LLM'].map((t) => (
            <Link key={t} component={RouterLink} to={`/catalog?q=${encodeURIComponent(t)}`}
              sx={{ color: '#fff', fontSize: 13, fontWeight: 600, px: 1.5, py: 0.5, borderRadius: '2em', bgcolor: 'rgba(255,255,255,.14)',
                border: '1px solid rgba(255,255,255,.25)', '&:hover': { bgcolor: 'rgba(255,255,255,.24)', textDecoration: 'none' } }}>
              {t}
            </Link>
          ))}
        </Stack>
      </PageBanner>

      <Box sx={{ display: 'grid', gridTemplateColumns: { xs: '1fr', lg: 'minmax(0,1fr) 320px' }, gap: 4 }}>
        {/* Contenu principal */}
        <Box sx={{ minWidth: 0 }}>
          {user && <RecoRow title="Continuer" slot="continue" subtitle="reprenez là où vous vous êtes arrêté" initial={3} />}

          {topDomains.length > 0 && (
            <Box component="section" sx={{ mb: 5 }}>
              <SectionTitle actions={<Link component={RouterLink} to="/domains" sx={{ fontWeight: 600, fontSize: 14 }}>Tous les domaines ›</Link>}>
                Explorer par domaine
              </SectionTitle>
              <Box sx={{ display: 'grid', gap: 2, gridTemplateColumns: { xs: '1fr', sm: 'repeat(2, minmax(0,1fr))', md: 'repeat(4, minmax(0,1fr))' } }}>
                {topDomains.map((d) => <DomainTile key={d.slug} d={d} />)}
              </Box>
            </Box>
          )}

          <RecoRow title={user ? 'Recommandé pour vous' : 'Sélection pour démarrer'} slot="for-you"
            subtitle={user ? 'selon votre profil et vos interactions' : 'connectez-vous pour une sélection personnalisée'} />
          <RecoRow title="Tendances" slot="trending" subtitle="en forte progression cette semaine" />

          {featured.length > 0 && (
            <Box component="section">
              <SectionTitle>Par technologie</SectionTitle>
              <Stack direction="row" sx={{ flexWrap: 'wrap', gap: 1, mb: 2.5 }}>
                {featured.map((t) => (
                  <Box key={t.slug} component="button" onClick={() => setTech(t.slug)} aria-pressed={tech === t.slug}
                    sx={{ cursor: 'pointer', font: 'inherit', fontSize: 13, fontWeight: 600, px: 1.75, height: 32, borderRadius: '2em',
                      border: `1px solid ${tech === t.slug ? C.accent : C.border}`, bgcolor: tech === t.slug ? C.accent : C.canvas,
                      color: tech === t.slug ? '#fff' : C.fg, '&:hover': { borderColor: C.accent } }}>
                    {t.name}
                  </Box>
                ))}
              </Stack>
              {tech && <RecoRow title="" slot="by-technology" params={{ technology: tech }} />}
            </Box>
          )}
        </Box>

        {/* Colonne latérale */}
        <Stack component="aside" spacing={3} sx={{ minWidth: 0 }}>
          {user ? (
            <BorderBox>
              <Stack direction="row" spacing={1.5} sx={{ p: 2.5, alignItems: 'center' }}>
                <Avatar sx={{ width: 48, height: 48, bgcolor: C.accent, fontWeight: 700 }}>{user.displayName[0]?.toUpperCase()}</Avatar>
                <Box sx={{ minWidth: 0 }}>
                  <Typography sx={{ fontWeight: 700, color: C.heading }} noWrap>{user.displayName}</Typography>
                  <Typography variant="body2" color="text.secondary" noWrap>{user.email}</Typography>
                </Box>
              </Stack>
              <Stack direction="row" sx={{ borderTop: `1px solid ${C.borderMuted}` }}>
                <Button fullWidth component={RouterLink} to="/me" sx={{ borderRadius: 0, py: 1.25 }}>Mon espace</Button>
                <Box sx={{ width: '1px', bgcolor: C.borderMuted }} />
                <Button fullWidth component={RouterLink} to="/onboarding" sx={{ borderRadius: 0, py: 1.25 }}>Préférences</Button>
              </Stack>
            </BorderBox>
          ) : (
            <BorderBox>
              <Box sx={{ p: 2.5 }}>
                <Typography sx={{ fontWeight: 700, fontSize: 16, color: C.heading, mb: 0.75 }}>Rejoignez la communauté</Typography>
                <Typography variant="body2" color="text.secondary" sx={{ mb: 2 }}>
                  Sauvegardez des ressources, suivez votre progression et recevez des recommandations adaptées à votre métier.
                </Typography>
                <Button fullWidth variant="contained" component={RouterLink} to="/register" sx={{ mb: 1 }}>Créer un compte</Button>
                <Button fullWidth variant="outlined" component={RouterLink} to="/login">Se connecter</Button>
              </Box>
            </BorderBox>
          )}

          {user && !user.onboardingDone && (
            <BorderBox sx={{ borderLeft: `4px solid ${C.attention}` }}>
              <Box sx={{ p: 2 }}>
                <Typography variant="body2" sx={{ mb: 1.25 }}>Indiquez votre métier, vos technologies et votre niveau pour de meilleures recommandations.</Typography>
                <Button size="small" variant="contained" component={RouterLink} to="/onboarding">Configurer mon profil</Button>
              </Box>
            </BorderBox>
          )}

          {user && inProgress.length > 0 && (
            <BorderBox title="En cours">
              <Stack component="ul" sx={{ p: 0, m: 0, listStyle: 'none' }}>
                {inProgress.slice(0, 6).map((p) => (
                  <Box component="li" key={p.resource.id} sx={{ px: 2.5, py: 1.25, borderTop: `1px solid ${C.borderMuted}`, '&:first-of-type': { borderTop: 0 } }}>
                    <Link component={RouterLink} to={`/resources/${p.resource.id}`} sx={{ fontWeight: 600, fontSize: 14, color: C.heading, display: 'block' }} noWrap>
                      {p.resource.title}
                    </Link>
                    <Box sx={{ mt: 0.75, height: 6, borderRadius: 3, bgcolor: C.inset, overflow: 'hidden' }}>
                      <Box sx={{ width: `${p.percent}%`, height: '100%', bgcolor: C.success }} />
                    </Box>
                  </Box>
                ))}
              </Stack>
            </BorderBox>
          )}

          <BorderBox title="Populaires">
            <Box sx={{ p: 2 }}><RecoRow title="" slot="popular" columns={1} initial={4} compact /></Box>
          </BorderBox>

          {featured.length > 0 && (
            <BorderBox title="Technologies">
              <Stack direction="row" sx={{ flexWrap: 'wrap', gap: 0.75, p: 2 }}>
                {featured.map((t) => <Topic key={t.slug} name={t.name} to={`/catalog?technology=${t.slug}`} />)}
              </Stack>
            </BorderBox>
          )}

          <BorderBox title="Nouveautés"><NewList /></BorderBox>
        </Stack>
      </Box>
    </>
  )
}

function NewList() {
  const [items, setItems] = useState<{ id: number; title: string; type: string }[]>([])
  useEffect(() => {
    api.get('/recommendations', { params: { slot: 'new', limit: 6 } })
      .then((r) => setItems(r.data.items.map((i: { resource: { id: number; title: string; resourceType: string } }) =>
        ({ id: i.resource.id, title: i.resource.title, type: i.resource.resourceType }))))
      .catch(() => undefined)
  }, [])
  return (
    <Stack component="ul" sx={{ p: 0, m: 0, listStyle: 'none' }}>
      {items.map((i) => (
        <Box component="li" key={i.id} sx={{ px: 2.5, py: 1.25, borderTop: `1px solid ${C.borderMuted}`, '&:first-of-type': { borderTop: 0 } }}>
          <Link component={RouterLink} to={`/resources/${i.id}`} sx={{ fontSize: 14, fontWeight: 600, color: C.heading }}>{i.title}</Link>
        </Box>
      ))}
      {items.length === 0 && <Box sx={{ p: 2, color: C.muted, fontSize: 14 }}>Aucune nouveauté.</Box>}
    </Stack>
  )
}
