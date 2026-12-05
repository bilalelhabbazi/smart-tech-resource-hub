import { Box, Button, FormControl, MenuItem, Pagination, Select, Skeleton, Stack, Typography } from '@mui/material'
import { useEffect, useState, type ReactNode } from 'react'
import { useSearchParams } from 'react-router-dom'
import { api } from '../api/client'
import { LANG_LABELS, LEVEL_LABELS, TYPE_LABELS } from '../api/labels'
import type { Domain, Page, ResourceCard, ResourceType, Taxonomy } from '../api/types'
import { BannerSearch, PageBanner, TechDot, TypeIcon } from '../components/Bits'
import ResourceRow from '../components/ResourceRow'
import { C } from '../theme'

function FilterItem({ active, onClick, children }: { active: boolean; onClick: () => void; children: ReactNode }) {
  return (
    <Box component="button" onClick={onClick} aria-pressed={active}
      sx={{ display: 'flex', alignItems: 'center', gap: 1, width: '100%', textAlign: 'left', font: 'inherit', fontSize: 14,
        border: 0, cursor: 'pointer', px: 1.25, py: 0.75, borderRadius: '4px', color: active ? C.accent : C.fg, position: 'relative',
        bgcolor: active ? C.accentSubtle : 'transparent', fontWeight: active ? 700 : 400,
        '&:hover': { bgcolor: active ? C.accentSubtle : C.subtle, color: C.accent } }}>
      {children}
    </Box>
  )
}

function Group({ title, children }: { title: string; children: ReactNode }) {
  return (
    <Box sx={{ px: 1.5, py: 2, borderTop: `1px solid ${C.borderMuted}` }}>
      <Typography sx={{ fontSize: 12, fontWeight: 700, color: C.muted, px: 1.25, mb: 0.75, textTransform: 'uppercase', letterSpacing: '.06em' }}>{title}</Typography>
      {children}
    </Box>
  )
}

export default function CatalogPage() {
  const [params, setParams] = useSearchParams()
  const [tax, setTax] = useState<Taxonomy | null>(null)
  const [page, setPage] = useState<Page<ResourceCard> | null>(null)
  const [loading, setLoading] = useState(false)
  const [moreTech, setMoreTech] = useState(false)
  const [domains, setDomains] = useState<Domain[]>([])

  useEffect(() => {
    api.get<Taxonomy>('/taxonomy').then((r) => setTax(r.data)).catch(() => undefined)
    api.get<Domain[]>('/taxonomy/domains').then((r) => setDomains(r.data)).catch(() => undefined)
  }, [])
  useEffect(() => {
    setLoading(true)
    const query: Record<string, string> = { size: '20' }
    params.forEach((v, k) => { if (v) query[k] = v })
    api.get<Page<ResourceCard>>('/resources', { params: query })
      .then((r) => setPage(r.data)).catch(() => setPage(null)).finally(() => setLoading(false))
  }, [params])

  const set = (k: string, v: string) => {
    const next = new URLSearchParams(params)
    if (v && params.get(k) !== v) next.set(k, v); else next.delete(k)
    if (k !== 'page') next.delete('page')
    setParams(next)
  }
  const is = (k: string, v: string) => params.get(k) === v
  const techs = tax?.technologies ?? []
  const shownTechs = moreTech ? techs : techs.slice(0, 12)
  const catSlug = params.get('category')
  const currentDomain = domains.find((d) => d.slug === params.get('domain'))
    ?? (catSlug ? domains.find((d) => d.subdomains.some((s) => s.slug === catSlug)) : undefined)
  const currentSub = catSlug ? currentDomain?.subdomains.find((s) => s.slug === catSlug) : undefined
  const legacyCats = (tax?.categories ?? []).filter((c) => c.resourceCount > 0 && !domains.some((d) => d.subdomains.some((s) => s.slug === c.slug)))
  const activeFilters = Array.from(params.keys()).filter((k) => !['page', 'sort', 'q'].includes(k)).length

  const extra: Record<string, string> = {}
  params.forEach((v, k) => { if (v && !['q', 'page'].includes(k)) extra[k] = v })
  const crumbs = [{ label: 'Accueil', to: '/' }, { label: 'Catalogue', to: '/catalog' },
    ...(currentDomain ? [{ label: currentDomain.name, to: `/domains/${currentDomain.slug}` }] : []),
    ...(currentSub ? [{ label: currentSub.name }] : [])]

  return (
    <>
    <PageBanner crumbs={crumbs}
      title={currentSub?.name ?? currentDomain?.name ?? 'Catalogue des ressources'}
      description={currentSub?.description ?? currentDomain?.description
        ?? 'Documentation officielle, cours, dépôts, vidéos et certifications — filtrez par domaine, type, technologie ou niveau.'}>
      <BannerSearch initial={params.get('q') ?? ''} extra={extra}
        placeholder={currentDomain ? `Rechercher dans ${currentSub?.name ?? currentDomain.name}…` : undefined} />
    </PageBanner>
    <Box sx={{ display: 'grid', gridTemplateColumns: { xs: '1fr', md: '280px minmax(0,1fr)' }, gap: 3, alignItems: 'start' }}>
      <Box component="aside" aria-label="Filtres" sx={{ border: `1px solid ${C.border}`, borderRadius: '6px', bgcolor: C.canvas,
        boxShadow: C.shadow, position: { md: 'sticky' }, top: { md: 84 }, maxHeight: { md: 'calc(100vh - 100px)' }, overflowY: { md: 'auto' } }}>
        <Typography sx={{ fontWeight: 700, fontSize: 15, color: C.heading, px: 2.5, py: 1.5 }}>Filtrer par</Typography>
        <Group title="Domaine">
          {domains.filter((d) => d.resourceCount > 0).map((d) => (
            <Box key={d.slug}>
              <FilterItem active={is('domain', d.slug)} onClick={() => {
                const next = new URLSearchParams(params); next.delete('category'); next.delete('page')
                if (params.get('domain') === d.slug) next.delete('domain'); else next.set('domain', d.slug)
                setParams(next)
              }}>
                <Box component="span" sx={{ flexGrow: 1, fontWeight: currentDomain?.slug === d.slug ? 600 : undefined }}>{d.name}</Box>
                <Box component="span" sx={{ fontSize: 12, px: 0.75, borderRadius: '2em', bgcolor: C.inset, color: C.muted, fontWeight: 600 }}>{d.resourceCount}</Box>
              </FilterItem>
              {currentDomain?.slug === d.slug && (
                <Box sx={{ pl: 1.5, borderLeft: `1px solid ${C.borderMuted}`, ml: 1.5, my: 0.5 }}>
                  {d.subdomains.filter((sd) => sd.resourceCount > 0).map((sd) => (
                    <FilterItem key={sd.slug} active={is('category', sd.slug)} onClick={() => {
                      const next = new URLSearchParams(params); next.delete('page'); next.set('domain', d.slug)
                      if (params.get('category') === sd.slug) next.delete('category'); else next.set('category', sd.slug)
                      setParams(next)
                    }}>
                      <Box component="span" sx={{ flexGrow: 1, fontSize: 13 }}>{sd.name}</Box>
                      <Box component="span" sx={{ fontSize: 12, color: C.muted }}>{sd.resourceCount}</Box>
                    </FilterItem>
                  ))}
                </Box>
              )}
            </Box>
          ))}
        </Group>
        <Group title="Type">
          {(tax?.types ?? []).map((t) => (
            <FilterItem key={t} active={is('type', t)} onClick={() => set('type', t)}>
              <TypeIcon type={t as ResourceType} />{TYPE_LABELS[t as ResourceType]}
            </FilterItem>
          ))}
        </Group>
        <Group title="Technologies">
          {shownTechs.map((t) => (
            <FilterItem key={t.slug} active={is('technology', t.slug)} onClick={() => set('technology', t.slug)}>
              <TechDot name={t.name} />
            </FilterItem>
          ))}
          {techs.length > 12 && (
            <Button size="small" variant="text" onClick={() => setMoreTech((m) => !m)} sx={{ ml: 0.5 }}>
              {moreTech ? 'Moins' : `Plus de technologies (${techs.length - 12})`}
            </Button>
          )}
        </Group>
        <Group title="Niveau">
          {(tax?.levels ?? []).map((l) => (
            <FilterItem key={l} active={is('level', l)} onClick={() => set('level', l)}>{LEVEL_LABELS[l]}</FilterItem>
          ))}
        </Group>
        <Group title="Langue">
          {(tax?.languages ?? []).map((l) => (
            <FilterItem key={l} active={is('language', l)} onClick={() => set('language', l)}>{LANG_LABELS[l] ?? l}</FilterItem>
          ))}
        </Group>
        <Group title="Durée">
          {[['30', '≤ 30 min'], ['120', '≤ 2 h'], ['600', '≤ 10 h']].map(([v, l]) => (
            <FilterItem key={v} active={is('maxDuration', v)} onClick={() => set('maxDuration', v)}>{l}</FilterItem>
          ))}
        </Group>
        {legacyCats.length > 0 && (
          <Group title="Autres catégories">
            {legacyCats.map((c) => (
              <FilterItem key={c.slug} active={is('category', c.slug)} onClick={() => set('category', c.slug)}>
                <Box component="span" sx={{ flexGrow: 1 }}>{c.name}</Box>
                <Box component="span" sx={{ fontSize: 12, color: C.muted }}>{c.resourceCount}</Box>
              </FilterItem>
            ))}
          </Group>
        )}
      </Box>

      <Box sx={{ minWidth: 0, border: `1px solid ${C.border}`, borderRadius: '6px', bgcolor: C.canvas, boxShadow: C.shadow, overflow: 'hidden' }}>
        <Stack direction="row" sx={{ alignItems: 'center', justifyContent: 'space-between', gap: 2, flexWrap: 'wrap',
          px: 2.5, py: 1.75, borderBottom: `1px solid ${C.border}`, bgcolor: C.subtle }}>
          <Box>
            <Typography component="h2" sx={{ fontSize: 16, fontWeight: 700, color: C.heading }} aria-live="polite">
              {page ? `${page.totalElements} résultat${page.totalElements > 1 ? 's' : ''}` : 'Recherche…'}
              {params.get('q') && <Box component="span" sx={{ fontWeight: 400 }}> pour « {params.get('q')} »</Box>}
            </Typography>
            {activeFilters > 0 && (
              <Button size="small" variant="text" sx={{ px: 0, mt: 0.5 }}
                onClick={() => setParams(params.get('q') ? new URLSearchParams({ q: params.get('q')! }) : new URLSearchParams())}>
                ✕ Effacer les filtres ({activeFilters})
              </Button>
            )}
          </Box>
          <FormControl size="small">
            <Select value={params.get('sort') ?? ''} displayEmpty onChange={(e) => set('sort', String(e.target.value))}
              inputProps={{ 'aria-label': 'Trier par' }} sx={{ minWidth: 190, bgcolor: C.canvas }}>
              <MenuItem value="">Trier : pertinence</MenuItem>
              <MenuItem value="newest">Trier : plus récents</MenuItem>
              <MenuItem value="title">Trier : titre</MenuItem>
              <MenuItem value="duration">Trier : durée</MenuItem>
            </Select>
          </FormControl>
        </Stack>

        <Box component="ul" sx={{ p: 0, m: 0 }}>
          {loading && !page
            ? Array.from({ length: 5 }).map((_, i) => <Skeleton key={i} height={110} sx={{ mx: 2.5 }} />)
            : page?.content.map((r) => <ResourceRow key={r.id} r={r} />)}
        </Box>
        {page && page.totalElements === 0 && (
          <Box sx={{ py: 8, textAlign: 'center' }}>
            <Typography sx={{ fontSize: 20, fontWeight: 600, mb: 1 }}>Aucun résultat</Typography>
            <Typography color="text.secondary">Essayez d'autres mots-clés ou retirez des filtres.</Typography>
          </Box>
        )}
        {page && page.totalPages > 1 && (
          <Stack sx={{ alignItems: 'center', py: 2.5, borderTop: `1px solid ${C.borderMuted}` }}>
            <Pagination count={page.totalPages} page={page.page + 1} shape="rounded" color="primary"
              onChange={(_, p) => set('page', String(p - 1))} />
          </Stack>
        )}
      </Box>
    </Box>
    </>
  )
}
