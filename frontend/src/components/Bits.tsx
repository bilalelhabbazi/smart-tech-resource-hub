import ArticleOutlinedIcon from '@mui/icons-material/ArticleOutlined'
import AutoStoriesOutlinedIcon from '@mui/icons-material/AutoStoriesOutlined'
import BuildOutlinedIcon from '@mui/icons-material/BuildOutlined'
import CodeIcon from '@mui/icons-material/Code'
import MenuBookOutlinedIcon from '@mui/icons-material/MenuBookOutlined'
import PlayCircleOutlineIcon from '@mui/icons-material/PlayCircleOutlined'
import SchoolOutlinedIcon from '@mui/icons-material/SchoolOutlined'
import StorageOutlinedIcon from '@mui/icons-material/StorageOutlined'
import WorkspacePremiumOutlinedIcon from '@mui/icons-material/WorkspacePremiumOutlined'
import SearchIcon from '@mui/icons-material/Search'
import { Box, InputBase, Link, Typography } from '@mui/material'
import type { SvgIconProps } from '@mui/material'
import { createContext, useContext, useEffect, useState, type FormEvent, type ReactNode } from 'react'
import { createPortal } from 'react-dom'
import { Link as RouterLink, useNavigate } from 'react-router-dom'
import type { ResourceType } from '../api/types'
import { C, techColor, TYPE_COLORS } from '../theme'

const ICONS: Record<ResourceType, (p: SvgIconProps) => ReactNode> = {
  COURSE: (p) => <SchoolOutlinedIcon {...p} />, VIDEO: (p) => <PlayCircleOutlineIcon {...p} />,
  DOCUMENTATION: (p) => <MenuBookOutlinedIcon {...p} />, REPOSITORY: (p) => <CodeIcon {...p} />,
  ARTICLE: (p) => <ArticleOutlinedIcon {...p} />, TOOL: (p) => <BuildOutlinedIcon {...p} />,
  BOOK: (p) => <AutoStoriesOutlinedIcon {...p} />, DATASET: (p) => <StorageOutlinedIcon {...p} />,
  CERTIFICATION: (p) => <WorkspacePremiumOutlinedIcon {...p} />,
}

export function TypeIcon({ type, size = 16, color }: { type: ResourceType; size?: number; color?: string }) {
  return <>{ICONS[type]({ sx: { fontSize: size, color: color ?? C.muted, flexShrink: 0 } })}</>
}

/** Pastille carrée colorée par type (équivalent de l'avatar dans une liste de discussions). */
export function TypeBadge({ type, size = 44 }: { type: ResourceType; size?: number }) {
  const col = TYPE_COLORS[type] ?? C.accent
  return (
    <Box sx={{ width: size, height: size, borderRadius: '8px', flexShrink: 0, display: 'grid', placeItems: 'center',
      bgcolor: `${col}14`, border: `1px solid ${col}33` }}>
      <TypeIcon type={type} size={Math.round(size * 0.5)} color={col} />
    </Box>
  )
}

/** Petite pastille de couleur + nom de technologie (style « langage principal »). */
export function TechDot({ name }: { name: string }) {
  return (
    <Box component="span" sx={{ display: 'inline-flex', alignItems: 'center', gap: 0.75, color: C.muted, fontSize: 12 }}>
      <Box component="span" sx={{ width: 12, height: 12, borderRadius: '50%', bgcolor: techColor(name),
        border: '1px solid rgba(31,35,40,0.15)' }} />
      {name}
    </Box>
  )
}

/** Méta-étiquette (« Label ») : petit badge rectangulaire. */
export function Label({ children, color }: { children: ReactNode; color?: string }) {
  return (
    <Box component="span" sx={{ display: 'inline-flex', alignItems: 'center', px: 0.75, height: 20, fontSize: 11,
      fontWeight: 700, letterSpacing: '.02em', textTransform: 'uppercase', lineHeight: '18px', borderRadius: '3px',
      border: `1px solid ${color ? `${color}55` : C.border}`, bgcolor: color ? `${color}10` : C.subtle,
      color: color ?? C.muted, whiteSpace: 'nowrap' }}>
      {children}
    </Box>
  )
}

/** Tag cliquable (étiquettes de discussion). */
export function Topic({ name, to }: { name: string; to?: string }) {
  const sx = { display: 'inline-flex', px: 1, height: 24, alignItems: 'center', fontSize: 12, fontWeight: 600,
    borderRadius: '4px', bgcolor: C.inset, color: '#3d4350', textDecoration: 'none', border: `1px solid ${C.borderMuted}`,
    '&:hover': { bgcolor: C.accentSubtle, color: C.accent, borderColor: '#b5d8ec', textDecoration: 'none' } }
  return to ? <Link component={RouterLink} to={to} sx={sx}>{name}</Link> : <Box component="span" sx={sx}>{name}</Box>
}

/** Panneau blanc bordé avec titre (widget de colonne / bloc de contenu). */
export function BorderBox({ title, actions, children, sx }: { title?: ReactNode; actions?: ReactNode; children: ReactNode; sx?: object }) {
  return (
    <Box sx={{ border: `1px solid ${C.border}`, borderRadius: '6px', bgcolor: C.canvas, overflow: 'hidden',
      boxShadow: C.shadow, ...sx }}>
      {title && (
        <Box sx={{ px: 2.5, py: 1.5, borderBottom: `1px solid ${C.borderMuted}`, display: 'flex',
          alignItems: 'center', justifyContent: 'space-between', gap: 2, fontWeight: 700, fontSize: 15, color: C.heading }}>
          <span>{title}</span>{actions}
        </Box>
      )}
      {children}
    </Box>
  )
}

/** Titre de section avec filet (« Recent Discussions », « Categories »…). */
export function SectionTitle({ children, actions }: { children: ReactNode; actions?: ReactNode }) {
  return (
    <Box sx={{ display: 'flex', alignItems: 'flex-end', justifyContent: 'space-between', gap: 2, mb: 2, pb: 1,
      borderBottom: `1px solid ${C.border}` }}>
      <Typography component="h2" sx={{ fontSize: 18, fontWeight: 700, color: C.heading }}>{children}</Typography>
      {actions}
    </Box>
  )
}

// ------------------------------------------------------------------ bannière de page (pleine largeur)
export const BannerSlotContext = createContext<HTMLElement | null>(null)

/**
 * Bannière bleue pleine largeur (titre, description, recherche) rendue sous la barre de titre.
 * Les pages la déclarent ; le Layout fournit l'emplacement.
 */
export function PageBanner({ title, description, children, crumbs }: {
  title: ReactNode; description?: ReactNode; children?: ReactNode; crumbs?: { label: string; to?: string }[]
}) {
  const slot = useContext(BannerSlotContext)
  const content = (
    <Box sx={{ position: 'relative', overflow: 'hidden', color: '#fff',
      background: `radial-gradient(circle at 85% 20%, rgba(255,255,255,.14) 0, transparent 40%),
        radial-gradient(circle at 10% 110%, rgba(255,255,255,.10) 0, transparent 35%),
        linear-gradient(135deg, #0478b4 0%, #035f8f 60%, #0b4a6e 100%)` }}>
      <Box sx={{ maxWidth: 1240, mx: 'auto', px: { xs: 2, md: 4 }, py: { xs: 4, md: 6 }, textAlign: 'center' }}>
        {crumbs && crumbs.length > 0 && (
          <Box sx={{ fontSize: 13, mb: 1.5, opacity: 0.9 }}>
            {crumbs.map((c, i) => (
              <Box component="span" key={i}>
                {i > 0 && <Box component="span" sx={{ mx: 0.75, opacity: 0.7 }}>›</Box>}
                {c.to ? <Link component={RouterLink} to={c.to} sx={{ color: '#fff', fontWeight: 600 }}>{c.label}</Link> : c.label}
              </Box>
            ))}
          </Box>
        )}
        <Typography component="h1" sx={{ fontSize: { xs: 26, md: 34 }, fontWeight: 700, lineHeight: 1.2, color: '#fff' }}>{title}</Typography>
        {description && (
          <Typography sx={{ mt: 1.25, fontSize: { xs: 15, md: 17 }, opacity: 0.92, maxWidth: 760, mx: 'auto' }}>{description}</Typography>
        )}
        {children && <Box sx={{ mt: 3, maxWidth: 720, mx: 'auto' }}>{children}</Box>}
      </Box>
    </Box>
  )
  return slot ? createPortal(content, slot) : content
}

/** Fil d'Ariane (pages sans bannière). */
export function Breadcrumbs({ items }: { items: { label: string; to?: string }[] }) {
  return (
    <Box component="nav" aria-label="Fil d'Ariane" sx={{ fontSize: 13, color: C.muted, mb: 2 }}>
      {items.map((c, i) => (
        <Box component="span" key={i}>
          {i > 0 && <Box component="span" sx={{ mx: 0.75 }}>›</Box>}
          {c.to ? <Link component={RouterLink} to={c.to} sx={{ fontWeight: 600 }}>{c.label}</Link> : <span>{c.label}</span>}
        </Box>
      ))}
    </Box>
  )
}

export function techSlug(name: string) {
  return name.toLowerCase().normalize('NFD').replace(/\p{M}/gu, '').replace(/#/g, 'sharp').replace(/\+/g, 'plus')
    .replace(/&/g, 'and').replace(/[^a-z0-9]+/g, '-').replace(/(^-|-$)/g, '')
}

/** Grande barre de recherche blanche de la bannière. */
export function BannerSearch({ initial = '', placeholder = 'Rechercher un cours, une documentation, un dépôt, une vidéo…', extra }: {
  initial?: string; placeholder?: string; extra?: Record<string, string>
}) {
  const nav = useNavigate()
  const [q, setQ] = useState(initial)
  useEffect(() => setQ(initial), [initial])
  return (
    <Box component="form" role="search"
      onSubmit={(e: FormEvent) => {
        e.preventDefault()
        const p = new URLSearchParams(extra)
        if (q.trim()) p.set('q', q.trim())
        nav(`/catalog?${p.toString()}`)
      }}
      sx={{ display: 'flex', bgcolor: '#fff', borderRadius: '6px', boxShadow: '0 8px 24px rgba(0,0,0,.18)', overflow: 'hidden',
        '&:focus-within': { boxShadow: '0 0 0 3px rgba(255,255,255,.45), 0 8px 24px rgba(0,0,0,.18)' } }}>
      <Box sx={{ display: 'flex', alignItems: 'center', pl: 2, color: C.muted }}><SearchIcon /></Box>
      <InputBase value={q} onChange={(e) => setQ(e.target.value)} placeholder={placeholder}
        inputProps={{ 'aria-label': 'Rechercher' }} sx={{ flexGrow: 1, px: 1.5, height: 52, fontSize: 16, color: C.fg }} />
      <Box component="button" type="submit"
        sx={{ border: 0, px: 3, font: 'inherit', fontWeight: 700, fontSize: 15, color: '#fff', bgcolor: C.accent, cursor: 'pointer',
          '&:hover': { bgcolor: C.accentDark } }}>
        Rechercher
      </Box>
    </Box>
  )
}
