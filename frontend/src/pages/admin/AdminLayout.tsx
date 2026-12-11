import { Box, CircularProgress, Link, Typography } from '@mui/material'
import { Suspense } from 'react'
import { NavLink, Outlet } from 'react-router-dom'
import { C } from '../../theme'
import { PageBanner } from '../../components/Bits'

const GROUPS: [string, [string, string][]][] = [
  ['Vue d\'ensemble', [['/admin', 'Tableau de bord']]],
  ['Contenu', [['/admin/resources', 'Ressources'], ['/admin/taxonomy', 'Taxonomie & sources'], ['/admin/jobs', 'Imports & liens']]],
  ['Recommandation', [['/admin/recommendation', 'Moteur'], ['/admin/models', 'Modèles & MLOps']]],
  ['Accès', [['/admin/users', 'Utilisateurs & audit']]],
  ['Aide', [['/admin/guide', "Guide de l'administrateur"]]],
]

/** Mise en page « paramètres » : navigation latérale groupée, indicateur bleu sur l'élément actif. */
export default function AdminLayout() {
  return (
    <>
      <PageBanner crumbs={[{ label: 'Accueil', to: '/' }, { label: 'Administration' }]} title="Administration"
        description="Catalogue, sources, moteur de recommandation, modèles et utilisateurs." />
      <Box sx={{ display: 'grid', gridTemplateColumns: { xs: '1fr', md: '220px minmax(0,1fr)' }, gap: 4 }}>
        <Box component="nav" aria-label="Administration" sx={{ alignSelf: 'start', position: { md: 'sticky' }, top: { md: 84 },
          border: `1px solid ${C.border}`, borderRadius: '6px', bgcolor: C.canvas, boxShadow: C.shadow, p: 1 }}>
          {GROUPS.map(([title, links], gi) => (
            <Box key={title} sx={{ mb: 1, pt: gi ? 1 : 0, borderTop: gi ? `1px solid ${C.borderMuted}` : 0 }}>
              <Typography sx={{ fontSize: 11, fontWeight: 700, color: C.muted, px: 1.25, py: 0.75, textTransform: 'uppercase', letterSpacing: '.06em' }}>{title}</Typography>
              {links.map(([to, label]) => (
                <Link key={to} component={NavLink} to={to} end={to === '/admin'}
                  sx={{ display: 'block', px: 1.25, py: 0.85, borderRadius: '4px', color: C.fg, fontSize: 14,
                    textDecoration: 'none', '&:hover': { bgcolor: C.subtle, color: C.accent, textDecoration: 'none' },
                    '&.active': { bgcolor: C.accentSubtle, color: C.accent, fontWeight: 700 } }}>
                  {label}
                </Link>
              ))}
            </Box>
          ))}
        </Box>
        <Box sx={{ minWidth: 0 }}><Suspense fallback={<CircularProgress />}><Outlet /></Suspense></Box>
      </Box>
    </>
  )
}
