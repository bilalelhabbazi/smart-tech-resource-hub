import LightbulbOutlinedIcon from '@mui/icons-material/LightbulbOutlined'
import SearchIcon from '@mui/icons-material/Search'
import { Alert, Box, Button, InputAdornment, Link, Skeleton, Stack, TextField, Typography } from '@mui/material'
import { useEffect, useMemo, useState } from 'react'
import { Link as RouterLink } from 'react-router-dom'
import { api, errorMessage } from '../api/client'
import type { GuideSection, PlatformGuide } from '../api/types'
import { C } from '../theme'
import { BorderBox, PageBanner } from './Bits'

const matches = (s: GuideSection, q: string) =>
  [s.title, s.summary, ...(s.steps ?? []), ...(s.tips ?? []), ...(s.items ?? []).flatMap((i) => [i.term, i.text])]
    .some((t) => t?.toLowerCase().includes(q))

/** Guide d'utilisation servi par le backend selon le rôle (utilisateur ou administrateur). */
export default function GuideView({ endpoint, crumbs, banner = true }: {
  endpoint: string; crumbs: { label: string; to?: string }[]; banner?: boolean
}) {
  const [guide, setGuide] = useState<PlatformGuide | null>(null)
  const [err, setErr] = useState<string | null>(null)
  const [q, setQ] = useState('')

  useEffect(() => {
    api.get<PlatformGuide>(endpoint).then((r) => setGuide(r.data)).catch((e) => setErr(errorMessage(e)))
  }, [endpoint])

  const sections = useMemo(() => {
    const f = q.trim().toLowerCase()
    return (guide?.sections ?? []).filter((s) => !f || matches(s, f))
  }, [guide, q])

  const go = (id: string) => document.getElementById(`guide-${id}`)?.scrollIntoView({ behavior: 'smooth', block: 'start' })

  if (err) return <Alert severity="error">{err}</Alert>

  return (
    <>
      {banner && guide && <PageBanner crumbs={crumbs} title={guide.title} description={guide.intro} />}
      {!banner && guide && (
        <Box sx={{ mb: 3 }}>
          <Typography component="h1" sx={{ fontSize: 22, fontWeight: 700, color: C.heading }}>{guide.title}</Typography>
          <Typography color="text.secondary" sx={{ mt: 0.5 }}>{guide.intro}</Typography>
        </Box>
      )}
      {!guide && <Skeleton variant="rounded" height={420} />}
      {guide && (
        <Box sx={{ display: 'grid', gridTemplateColumns: { xs: '1fr', md: '260px minmax(0,1fr)' }, gap: 3, alignItems: 'start' }}>
          <Box component="nav" aria-label="Sommaire du guide" sx={{ border: `1px solid ${C.border}`, borderRadius: '6px', bgcolor: C.canvas,
            boxShadow: C.shadow, p: 1.5, position: { md: 'sticky' }, top: { md: 84 } }}>
            <TextField fullWidth placeholder="Rechercher dans le guide…" value={q} onChange={(e) => setQ(e.target.value)} sx={{ mb: 1 }}
              slotProps={{ input: { startAdornment: <InputAdornment position="start"><SearchIcon sx={{ fontSize: 18 }} /></InputAdornment> } }} />
            <Typography sx={{ fontSize: 11, fontWeight: 700, color: C.muted, px: 1, py: 0.75, textTransform: 'uppercase', letterSpacing: '.06em' }}>Sommaire</Typography>
            {sections.map((s, i) => (
              <Box key={s.id} component="button" onClick={() => go(s.id)}
                sx={{ display: 'flex', gap: 1, width: '100%', textAlign: 'left', border: 0, bgcolor: 'transparent', cursor: 'pointer', font: 'inherit',
                  fontSize: 14, color: C.fg, px: 1, py: 0.75, borderRadius: '4px', '&:hover': { bgcolor: C.accentSubtle, color: C.accent } }}>
                <Box component="span" sx={{ color: C.muted, minWidth: 18 }}>{i + 1}.</Box>{s.title}
              </Box>
            ))}
            {sections.length === 0 && <Typography sx={{ px: 1, py: 1, fontSize: 13, color: C.muted }}>Aucune section ne correspond.</Typography>}
          </Box>

          <Stack spacing={2.5} sx={{ minWidth: 0 }}>
            {sections.map((s, i) => (
              <Box key={s.id} id={`guide-${s.id}`} sx={{ scrollMarginTop: 84 }}>
                <BorderBox title={`${i + 1}. ${s.title}`}>
                  <Box sx={{ p: 2.5 }}>
                    {s.summary && <Typography sx={{ fontSize: 15, mb: 2, color: '#3d4350' }}>{s.summary}</Typography>}
                    {s.steps && s.steps.length > 0 && (
                      <Box component="ol" sx={{ m: 0, mb: 2, p: 0, listStyle: 'none', counterReset: 'step' }}>
                        {s.steps.map((t, k) => (
                          <Box component="li" key={k} sx={{ display: 'flex', gap: 1.5, mb: 1.25, fontSize: 14, lineHeight: 1.6 }}>
                            <Box sx={{ flexShrink: 0, width: 24, height: 24, borderRadius: '50%', bgcolor: C.accent, color: '#fff', fontSize: 12,
                              fontWeight: 700, display: 'grid', placeItems: 'center', mt: '1px' }}>{k + 1}</Box>
                            <Box sx={{ minWidth: 0, wordBreak: 'break-word' }}>{t}</Box>
                          </Box>
                        ))}
                      </Box>
                    )}
                    {s.items && s.items.length > 0 && (
                      <Box sx={{ border: `1px solid ${C.borderMuted}`, borderRadius: '6px', mb: 2, overflow: 'hidden' }}>
                        {s.items.map((it, k) => (
                          <Box key={k} sx={{ display: 'grid', gridTemplateColumns: { xs: '1fr', sm: '200px minmax(0,1fr)' }, gap: { xs: 0.25, sm: 2 },
                            px: 2, py: 1.25, borderTop: k ? `1px solid ${C.borderMuted}` : 0, fontSize: 14, bgcolor: k % 2 ? C.subtle : C.canvas }}>
                            <Box sx={{ fontWeight: 700, color: C.heading, wordBreak: 'break-word' }}>{it.term}</Box>
                            <Box sx={{ color: '#3d4350', wordBreak: 'break-word', lineHeight: 1.6 }}>{it.text}</Box>
                          </Box>
                        ))}
                      </Box>
                    )}
                    {s.tips?.map((t, k) => (
                      <Stack key={k} direction="row" spacing={1.25} sx={{ p: 1.5, mb: 1, borderRadius: '6px', bgcolor: '#fff8e6',
                        border: '1px solid #f3d58a', fontSize: 14, lineHeight: 1.55 }}>
                        <LightbulbOutlinedIcon sx={{ fontSize: 20, color: C.attention, flexShrink: 0 }} />
                        <Box sx={{ minWidth: 0, wordBreak: 'break-word' }}>{t}</Box>
                      </Stack>
                    ))}
                    {s.links && s.links.length > 0 && (
                      <Stack direction="row" sx={{ flexWrap: 'wrap', gap: 1, mt: 1.5 }}>
                        {s.links.map((l) => <Button key={l.to} size="small" variant="outlined" component={RouterLink} to={l.to}>{l.label}</Button>)}
                      </Stack>
                    )}
                  </Box>
                </BorderBox>
              </Box>
            ))}
            <Typography variant="caption" color="text.secondary">
              Une question non couverte ? <Link component={RouterLink} to={guide.audience === 'ADMIN' ? '/admin/users' : '/me'}>
                {guide.audience === 'ADMIN' ? 'Consultez le journal d’audit' : 'Retournez à votre espace'}</Link>.
            </Typography>
          </Stack>
        </Box>
      )}
    </>
  )
}
