import AutoAwesomeOutlinedIcon from '@mui/icons-material/AutoAwesomeOutlined'
import { Box, Link, Stack, Typography } from '@mui/material'
import { Link as RouterLink } from 'react-router-dom'
import { duration, LEVEL_LABELS, TYPE_LABELS } from '../api/labels'
import type { ResourceCard } from '../api/types'
import { C, TYPE_COLORS } from '../theme'
import { viewerFor } from './inPlatform'
import { Label, TypeBadge } from './Bits'

interface Props {
  r: ResourceCard
  reason?: string
  onOpen?: () => void
  compact?: boolean
}

/** Carte de ressource (widgets de recommandation) : vignette ou pastille, titre, extrait, méta. */
export default function ResourceCardView({ r, reason, onOpen, compact }: Props) {
  const col = TYPE_COLORS[r.resourceType] ?? C.accent
  return (
    <Box sx={{ border: `1px solid ${C.border}`, borderRadius: '6px', height: '100%', display: 'flex', flexDirection: 'column',
      bgcolor: C.canvas, minWidth: 0, boxShadow: C.shadow, overflow: 'hidden', transition: 'box-shadow .15s, transform .15s',
      '&:hover': { boxShadow: C.shadowHover, transform: 'translateY(-1px)' } }}>
      {r.thumbnailUrl && !compact ? (
        <Link component={RouterLink} to={`/resources/${r.id}`} onClick={onOpen} sx={{ display: 'block' }}>
          <Box component="img" src={r.thumbnailUrl} alt="" loading="lazy"
            sx={{ width: '100%', aspectRatio: '16 / 9', objectFit: 'cover', display: 'block', borderBottom: `1px solid ${C.border}` }} />
        </Link>
      ) : !compact && <Box sx={{ height: 4, bgcolor: col }} />}
      <Box sx={{ p: 2, display: 'flex', flexDirection: 'column', flexGrow: 1 }}>
        <Stack direction="row" spacing={1.5} sx={{ alignItems: 'flex-start', minWidth: 0 }}>
          {(!r.thumbnailUrl || compact) && <TypeBadge type={r.resourceType} size={36} />}
          <Box sx={{ minWidth: 0, flexGrow: 1 }}>
            <Link component={RouterLink} to={`/resources/${r.id}`} onClick={onOpen}
              sx={{ fontWeight: 700, fontSize: 15, lineHeight: 1.35, color: C.heading, display: '-webkit-box', WebkitLineClamp: 2,
                WebkitBoxOrient: 'vertical', overflow: 'hidden', '&:hover': { color: C.accent, textDecoration: 'none' } }}>
              {r.title}
            </Link>
            {r.publisher && <Typography sx={{ fontSize: 12, color: C.muted, mt: 0.25 }} noWrap>{r.publisher}</Typography>}
          </Box>
        </Stack>
        {!compact && (
          <Typography variant="body2" sx={{ mt: 1, mb: 1.5, fontSize: 13, color: '#4a505b', flexGrow: 1,
            display: '-webkit-box', WebkitLineClamp: 2, WebkitBoxOrient: 'vertical', overflow: 'hidden' }}>
            {r.description || ' '}
          </Typography>
        )}
        <Stack direction="row" sx={{ flexWrap: 'wrap', gap: 0.75, alignItems: 'center', mt: compact ? 1.25 : 0 }}>
          <Label color={col}>{TYPE_LABELS[r.resourceType]}</Label>
          {r.level && <Label>{LEVEL_LABELS[r.level]}</Label>}
          {duration(r.estimatedDuration) && <Box component="span" sx={{ fontSize: 12, color: C.muted }}>{duration(r.estimatedDuration)}</Box>}
          {viewerFor(r) !== 'link' && <Box component="span" sx={{ fontSize: 12, color: C.success, fontWeight: 700 }}>● Intégré</Box>}
        </Stack>
      </Box>
      {reason && (
        <Stack direction="row" spacing={0.75} title={reason}
          sx={{ px: 2, py: 1, bgcolor: C.subtle, borderTop: `1px solid ${C.borderMuted}`, alignItems: 'center', color: C.muted, minWidth: 0 }}>
          <AutoAwesomeOutlinedIcon sx={{ fontSize: 14, color: C.accent }} />
          <Typography variant="caption" noWrap>{reason}</Typography>
        </Stack>
      )}
    </Box>
  )
}
