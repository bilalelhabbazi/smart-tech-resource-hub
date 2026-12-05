import AccountTreeOutlinedIcon from '@mui/icons-material/AccountTreeOutlined'
import AssignmentOutlinedIcon from '@mui/icons-material/AssignmentOutlined'
import BarChartOutlinedIcon from '@mui/icons-material/BarChartOutlined'
import BusinessOutlinedIcon from '@mui/icons-material/BusinessOutlined'
import CategoryOutlinedIcon from '@mui/icons-material/CategoryOutlined'
import CellTowerOutlinedIcon from '@mui/icons-material/CellTowerOutlined'
import CloudOutlinedIcon from '@mui/icons-material/CloudOutlined'
import CodeOutlinedIcon from '@mui/icons-material/CodeOutlined'
import FactCheckOutlinedIcon from '@mui/icons-material/FactCheckOutlined'
import InsightsOutlinedIcon from '@mui/icons-material/InsightsOutlined'
import LanOutlinedIcon from '@mui/icons-material/LanOutlined'
import LinkOutlinedIcon from '@mui/icons-material/LinkOutlined'
import PrecisionManufacturingOutlinedIcon from '@mui/icons-material/PrecisionManufacturingOutlined'
import PublicOutlinedIcon from '@mui/icons-material/PublicOutlined'
import SchoolOutlinedIcon from '@mui/icons-material/SchoolOutlined'
import SecurityOutlinedIcon from '@mui/icons-material/SecurityOutlined'
import SportsEsportsOutlinedIcon from '@mui/icons-material/SportsEsportsOutlined'
import StorageOutlinedIcon from '@mui/icons-material/StorageOutlined'
import SupportAgentOutlinedIcon from '@mui/icons-material/SupportAgentOutlined'
import { Box, Link, Stack, Typography } from '@mui/material'
import type { SvgIconComponent } from '@mui/icons-material'
import { Link as RouterLink } from 'react-router-dom'
import type { Domain } from '../api/types'
import { C } from '../theme'

const ICONS: Record<string, [SvgIconComponent, string]> = {
  'developpement-logiciel': [CodeOutlinedIcon, '#037dbc'],
  'data-big-data-and-ia': [InsightsOutlinedIcon, '#7b4fd6'],
  'bases-de-donnees': [StorageOutlinedIcon, '#137f87'],
  cybersecurity: [SecurityOutlinedIcon, '#d0021b'],
  'cloud-and-devops': [CloudOutlinedIcon, '#0b84d8'],
  'reseaux-and-systemes': [LanOutlinedIcon, '#4a5568'],
  'bi-and-analytics': [BarChartOutlinedIcon, '#d4680f'],
  'hardware-iot-and-robotique': [PrecisionManufacturingOutlinedIcon, '#2f855a'],
  'jeux-xr-and-medias': [SportsEsportsOutlinedIcon, '#c53078'],
  'blockchain-and-web3': [LinkOutlinedIcon, '#5a67d8'],
  'gis-and-calcul-scientifique': [PublicOutlinedIcon, '#2b6cb0'],
  'systemes-d-information': [AccountTreeOutlinedIcon, '#6b46c1'],
  'test-and-qualite': [FactCheckOutlinedIcon, '#1e8e3e'],
  'gestion-it': [AssignmentOutlinedIcon, '#975a16'],
  telecoms: [CellTowerOutlinedIcon, '#0987a0'],
  'domaines-sectoriels': [BusinessOutlinedIcon, '#718096'],
  'support-and-operations': [SupportAgentOutlinedIcon, '#dd6b20'],
  fondamentaux: [SchoolOutlinedIcon, '#2c5282'],
}

export function domainIcon(slug: string): [SvgIconComponent, string] {
  return ICONS[slug] ?? [CategoryOutlinedIcon, C.accent]
}

export function DomainIcon({ slug, size = 48 }: { slug: string; size?: number }) {
  const [Icon, col] = domainIcon(slug)
  return (
    <Box sx={{ width: size, height: size, borderRadius: '50%', bgcolor: `${col}14`, display: 'grid', placeItems: 'center', flexShrink: 0 }}>
      <Icon sx={{ fontSize: size * 0.52, color: col }} />
    </Box>
  )
}

/** Tuile de catégorie (grille d'accueil) : icône, nom, description, compteurs. */
export default function DomainTile({ d, compact }: { d: Domain; compact?: boolean }) {
  return (
    <Link component={RouterLink} to={`/domains/${d.slug}`} underline="none"
      sx={{ display: 'flex', flexDirection: 'column', alignItems: compact ? 'flex-start' : 'center', textAlign: compact ? 'left' : 'center',
        p: compact ? 2 : 3, height: '100%', border: `1px solid ${C.border}`, borderRadius: '6px', bgcolor: C.canvas,
        boxShadow: C.shadow, color: C.fg, transition: 'all .15s',
        '&:hover': { boxShadow: C.shadowHover, borderColor: '#b5d8ec', transform: 'translateY(-2px)', textDecoration: 'none' } }}>
      <Stack direction={compact ? 'row' : 'column'} spacing={compact ? 1.5 : 0} sx={{ alignItems: 'center', mb: compact ? 1 : 0 }}>
        <DomainIcon slug={d.slug} size={compact ? 40 : 56} />
        <Typography sx={{ fontWeight: 700, fontSize: 16, color: C.heading, mt: compact ? 0 : 1.5 }}>{d.name}</Typography>
      </Stack>
      {!compact && d.description && (
        <Typography sx={{ fontSize: 13, color: C.muted, mt: 0.75, lineHeight: 1.5, display: '-webkit-box', WebkitLineClamp: 3,
          WebkitBoxOrient: 'vertical', overflow: 'hidden' }}>{d.description}</Typography>
      )}
      <Box sx={{ flexGrow: 1 }} />
      <Stack direction="row" sx={{ mt: 2, pt: 1.5, width: '100%', borderTop: `1px solid ${C.borderMuted}`, fontSize: 12, color: C.muted,
        justifyContent: compact ? 'flex-start' : 'space-around', gap: 2 }}>
        <Box sx={{ whiteSpace: 'nowrap' }}><Box component="b" sx={{ color: C.heading, fontSize: 15, display: 'block' }}>{d.resourceCount}</Box>ressources</Box>
        <Box sx={{ whiteSpace: 'nowrap' }}><Box component="b" sx={{ color: C.heading, fontSize: 15, display: 'block' }}>{d.subdomains.length}</Box>sous-domaines</Box>
      </Stack>
    </Link>
  )
}
