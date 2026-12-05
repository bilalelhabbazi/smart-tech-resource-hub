import SearchIcon from '@mui/icons-material/Search'
import { Alert, Box, Button, InputAdornment, Link, Skeleton, Stack, TextField, Typography } from '@mui/material'
import { useEffect, useMemo, useState } from 'react'
import { Link as RouterLink } from 'react-router-dom'
import { api, errorMessage } from '../api/client'
import type { Career } from '../api/types'
import { BorderBox, Label, PageBanner, SectionTitle, Topic } from '../components/Bits'
import { DomainIcon } from '../components/DomainTile'
import { useAuth } from '../context/AuthContext'
import { C } from '../theme'

/** Métiers de l'informatique (feuille « Métiers ») avec les sous-domaines à étudier pour chacun. */
export default function CareersPage() {
  const { user } = useAuth()
  const [careers, setCareers] = useState<Career[] | null>(null)
  const [err, setErr] = useState<string | null>(null)
  const [filter, setFilter] = useState('')

  useEffect(() => { api.get<Career[]>('/taxonomy/careers').then((r) => setCareers(r.data)).catch((e) => setErr(errorMessage(e))) }, [])

  const groups = useMemo(() => {
    const f = filter.trim().toLowerCase()
    const list = (careers ?? []).filter((c) => !f || [c.name, c.mission, c.skills, c.domain, c.area].some((x) => x?.toLowerCase().includes(f)))
    const m = new Map<string, Career[]>()
    list.forEach((c) => { const k = c.domain ?? 'Autres'; m.set(k, [...(m.get(k) ?? []), c]) })
    return Array.from(m.entries())
  }, [careers, filter])

  return (
    <Box>
      <PageBanner crumbs={[{ label: 'Accueil', to: '/' }, { label: 'Métiers' }]} title="Métiers de l'informatique"
        description={careers ? `${careers.length} métiers · mission, compétences clés et parcours de ressources pour chacun` : 'Chargement…'}>
        <TextField fullWidth placeholder="Filtrer les métiers (ex. data, sécurité, cloud)…" value={filter} onChange={(e) => setFilter(e.target.value)}
          sx={{ '& .MuiOutlinedInput-root': { bgcolor: '#fff', height: 52, fontSize: 16, boxShadow: '0 8px 24px rgba(0,0,0,.18)' },
            '& .MuiOutlinedInput-notchedOutline': { border: 0 } }}
          slotProps={{ input: { startAdornment: <InputAdornment position="start"><SearchIcon /></InputAdornment> } }} />
      </PageBanner>
      {err && <Alert severity="error" sx={{ mb: 2 }}>{err}</Alert>}
      {!careers && <Stack spacing={2}>{Array.from({ length: 4 }).map((_, i) => <Skeleton key={i} variant="rounded" height={160} />)}</Stack>}
      {groups.map(([domain, list]) => (
        <Box key={domain} sx={{ mb: 4 }}>
          <SectionTitle>{domain}</SectionTitle>
          <Box sx={{ display: 'grid', gap: 2, gridTemplateColumns: { xs: '1fr', md: '1fr 1fr' } }}>
            {list.map((c) => (
              <BorderBox key={c.slug} sx={{ display: 'flex', flexDirection: 'column' }}>
                <Box sx={{ p: 2, flexGrow: 1 }}>
                  <Stack direction="row" sx={{ alignItems: 'center', gap: 1.5, mb: 1.25 }}>
                    {c.domainSlug && <DomainIcon slug={c.domainSlug} size={40} />}
                    <Box sx={{ minWidth: 0 }}>
                      <Typography sx={{ fontWeight: 700, fontSize: 16, color: C.heading }}>{c.name}</Typography>
                      {c.levelHint && <Label>{c.levelHint}</Label>}
                    </Box>
                  </Stack>
                  <Typography sx={{ fontSize: 14, mb: 1 }}>{c.mission}</Typography>
                  <Typography sx={{ fontSize: 12, color: C.muted, mb: 1.5 }}><b>Compétences clés :</b> {c.skills}</Typography>
                  <Typography sx={{ fontSize: 12, fontWeight: 600, color: C.muted, mb: 0.5 }}>Parcours conseillé</Typography>
                  <Stack direction="row" sx={{ flexWrap: 'wrap', gap: 0.75 }}>
                    {c.subdomains.map((s) => <Topic key={s.slug} name={s.name} to={`/catalog?category=${s.slug}`} />)}
                  </Stack>
                </Box>
                <Stack direction="row" sx={{ px: 2, py: 1, borderTop: `1px solid ${C.borderMuted}`, alignItems: 'center', gap: 1 }}>
                  {c.domainSlug && <Link component={RouterLink} to={`/domains/${c.domainSlug}`} sx={{ fontSize: 12 }}>Domaine : {c.domain}</Link>}
                  <Box sx={{ flexGrow: 1 }} />
                  <Button size="small" component={RouterLink} to={user ? `/onboarding?career=${c.slug}` : '/register'}>
                    Choisir ce métier
                  </Button>
                </Stack>
              </BorderBox>
            ))}
          </Box>
        </Box>
      ))}
      {careers && groups.length === 0 && <Typography color="text.secondary">Aucun métier ne correspond.</Typography>}
    </Box>
  )
}
